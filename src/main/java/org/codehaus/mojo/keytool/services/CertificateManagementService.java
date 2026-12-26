package org.codehaus.mojo.keytool.services;

/*
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */

import javax.inject.Named;
import javax.inject.Singleton;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.Key;
import java.security.KeyStore;
import java.security.KeyStoreException;
import java.security.NoSuchAlgorithmException;
import java.security.UnrecoverableKeyException;
import java.security.cert.Certificate;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Service for managing certificates in keystores using Java KeyStore API.
 * Follows Single Responsibility Principle (SOLID-S).
 *
 * @since 2.0
 */
@Named
@Singleton
public class CertificateManagementService {

    private static final Logger log = LoggerFactory.getLogger(CertificateManagementService.class);

    /**
     * Import a certificate into a keystore.
     * <p>
     * This method supports two scenarios:
     * <ul>
     *   <li>Importing a trusted certificate (new alias or replacing a trusted certificate)</li>
     *   <li>Importing a certificate reply to replace the certificate chain of an existing key pair</li>
     * </ul>
     *
     * @param keystoreFile keystore file
     * @param keystoreType keystore type (e.g., "JKS", "PKCS12")
     * @param keystorePassword keystore password
     * @param alias certificate alias
     * @param certificateFile certificate file to import
     * @param skipIfAliasExists if true, skip import if alias already exists
     * @param keyPassword password for the private key (if different from keystore password); may be null
     * @throws KeyStoreException if keystore operation fails
     * @throws IOException if file operations fail
     * @throws NoSuchAlgorithmException if algorithm is not available
     * @throws CertificateException if certificate is invalid
     */
    public void importCertificate(
            File keystoreFile,
            String keystoreType,
            char[] keystorePassword,
            String alias,
            File certificateFile,
            boolean skipIfAliasExists,
            char[] keyPassword)
            throws KeyStoreException, IOException, NoSuchAlgorithmException, CertificateException {
        Path keystoreFilePath = keystoreFile == null ? null : keystoreFile.toPath();
        Path certificateFilePath = certificateFile == null ? null : certificateFile.toPath();

        KeyStore keystore = loadOrCreateKeyStore(keystoreFilePath, keystoreType, keystorePassword);

        if (skipIfAliasExists && keystore.containsAlias(alias)) {
            log.info("Certificate alias '{}' already exists in keystore. Skipping import.", alias);
            return;
        }

        Certificate certificate = loadCertificate(certificateFilePath);

        // Check if the alias contains a key entry (private key + certificate chain)
        if (keystore.containsAlias(alias) && keystore.isKeyEntry(alias)) {
            // This is a certificate reply - we need to replace the certificate chain
            // while keeping the private key intact
            try {
                // Use keyPassword if provided, otherwise fall back to keystorePassword
                // In keytool, if -keypass is not specified, it defaults to -storepass
                char[] actualKeyPassword = keyPassword != null ? keyPassword : keystorePassword;
                Key key = keystore.getKey(alias, actualKeyPassword);

                // Create a new certificate chain with the imported certificate
                // In a proper implementation, we should validate that the certificate's public key
                // matches the private key's public key
                Certificate[] newChain = new Certificate[] {certificate};

                // Replace the key entry with the new certificate chain
                keystore.setKeyEntry(alias, key, actualKeyPassword, newChain);
                saveKeyStore(keystore, keystoreFilePath, keystorePassword);

                log.info("Certificate reply was imported for key pair alias '{}'", alias);
            } catch (UnrecoverableKeyException e) {
                throw new KeyStoreException(
                        "Cannot retrieve private key for alias '" + alias
                                + "'. The key password may differ from the store password.",
                        e);
            }
        } else {
            // This is a trusted certificate entry
            keystore.setCertificateEntry(alias, certificate);
            saveKeyStore(keystore, keystoreFilePath, keystorePassword);

            log.info("Certificate was added to keystore");
        }
    }

    /**
     * Export a certificate from keystore to file.
     *
     * @param keystoreFile keystore file
     * @param keystoreType keystore type
     * @param keystorePassword keystore password
     * @param alias certificate alias
     * @param outputFile output file for certificate
     * @throws Exception if operation fails
     */
    public void exportCertificate(
            File keystoreFile, String keystoreType, char[] keystorePassword, String alias, File outputFile)
            throws Exception {
        Path keystoreFilePath = FileMessages.toPath(keystoreFile);
        Path outputFilePath = FileMessages.toPath(outputFile);

        KeyStore keystore = loadOrCreateKeyStore(keystoreFilePath, keystoreType, keystorePassword);

        if (!keystore.containsAlias(alias)) {
            throw new KeyStoreException("Alias '" + alias + "' does not exist in keystore");
        }

        Certificate cert = keystore.getCertificate(alias);
        if (cert == null) {
            throw new KeyStoreException("No certificate found for alias: " + alias);
        }

        Path parentDir = outputFilePath.getParent();
        if (parentDir != null && !Files.exists(parentDir)) {
            Files.createDirectories(parentDir);
        }

        try (OutputStream fos = Files.newOutputStream(outputFilePath)) {
            fos.write(cert.getEncoded());
        }

        log.info("Certificate exported to: {}", outputFilePath.toAbsolutePath());
    }

    /**
     * Delete an alias from keystore.
     *
     * @param keystoreFile keystore file
     * @param keystoreType keystore type
     * @param keystorePassword keystore password
     * @param alias alias to delete
     * @throws Exception if operation fails
     */
    public void deleteAlias(File keystoreFile, String keystoreType, char[] keystorePassword, String alias)
            throws Exception {
        Path keystoreFilePath = FileMessages.toPath(keystoreFile);

        KeyStore keystore = loadOrCreateKeyStore(keystoreFilePath, keystoreType, keystorePassword);

        if (!keystore.containsAlias(alias)) {
            log.warn("Alias '{}' does not exist in keystore", alias);
            return;
        }

        keystore.deleteEntry(alias);
        saveKeyStore(keystore, keystoreFilePath, keystorePassword);

        log.info("Deleted alias: {}", alias);
    }

    /**
     * Load or create keystore.
     */
    private KeyStore loadOrCreateKeyStore(Path keystoreFile, String keystoreType, char[] password)
            throws KeyStoreException, IOException, NoSuchAlgorithmException, CertificateException {

        KeyStore keystore = KeyStore.getInstance(keystoreType != null ? keystoreType : KeyStore.getDefaultType());

        if (Files.exists(keystoreFile)) {
            try (InputStream fis = FileMessages.openInput(keystoreFile)) {
                keystore.load(fis, password);
            }
        } else {
            keystore.load(null, password);
        }

        return keystore;
    }

    /**
     * Load certificate from file.
     */
    private Certificate loadCertificate(Path certificateFile) throws IOException, CertificateException {
        CertificateFactory certFactory = CertificateFactory.getInstance("X.509");

        try (InputStream is = FileMessages.openInput(certificateFile)) {
            return certFactory.generateCertificate(is);
        }
    }

    /**
     * Save keystore to file.
     */
    private void saveKeyStore(KeyStore keystore, Path keystoreFile, char[] password)
            throws KeyStoreException, IOException, NoSuchAlgorithmException, CertificateException {

        Path parentDir = keystoreFile.getParent();
        if (parentDir != null && !Files.exists(parentDir)) {
            Files.createDirectories(parentDir);
        }

        try (OutputStream fos = Files.newOutputStream(keystoreFile)) {
            keystore.store(fos, password);
        }
    }
}
