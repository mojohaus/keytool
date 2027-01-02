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

import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.Base64;
import java.util.Date;

import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cert.X509v3CertificateBuilder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests for CertificateManagementService.
 */
public class CertificateManagementServiceTest {

    @TempDir
    public Path tempFolder;

    private CertificateManagementService service;

    @BeforeEach
    void setUp() {
        service = new CertificateManagementService();
    }

    @Test
    void importCertificate() throws Exception {
        Path keystoreFile = tempFolder.resolve("test.jks");
        Path certFile = createTestCertificateFile();

        char[] password = "changeit".toCharArray();
        String alias = "testcert";

        service.importCertificate(keystoreFile.toFile(), "JKS", password, alias, certFile.toFile(), false, null);

        // Verify keystore was created and contains the certificate
        assertTrue(Files.exists(keystoreFile), "Keystore should exist");

        KeyStore ks = KeyStore.getInstance("JKS");
        try (InputStream fis = Files.newInputStream(keystoreFile)) {
            ks.load(fis, password);
        }

        assertTrue(ks.containsAlias(alias), "Certificate should exist in keystore");
    }

    @Test
    void importCertificateSkipIfExists() throws Exception {
        Path keystoreFile = tempFolder.resolve("test-skip.jks");
        Path certFile = createTestCertificateFile();

        char[] password = "changeit".toCharArray();
        String alias = "testcert";

        // First import
        service.importCertificate(keystoreFile.toFile(), "JKS", password, alias, certFile.toFile(), false, null);

        Certificate imported = loadCertificate(keystoreFile, password, alias);

        // Second import, of another certificate, with skipIfExists=true
        Path otherCertFile = createTestCertificateFile();
        service.importCertificate(keystoreFile.toFile(), "JKS", password, alias, otherCertFile.toFile(), true, null);

        assertEquals(imported, loadCertificate(keystoreFile, password, alias), "Existing certificate should stay");
    }

    @Test
    void exportCertificate() throws Exception {
        Path keystoreFile = tempFolder.resolve("export-test.jks");
        Path certFile = createTestCertificateFile();
        Path exportFile = tempFolder.resolve("exported.cer");

        char[] password = "changeit".toCharArray();
        String alias = "testcert";

        // First import a certificate
        service.importCertificate(keystoreFile.toFile(), "JKS", password, alias, certFile.toFile(), false, null);

        // Then export it
        service.exportCertificate(keystoreFile.toFile(), "JKS", password, alias, exportFile.toFile());

        try (InputStream fis = Files.newInputStream(exportFile)) {
            assertEquals(
                    loadCertificate(keystoreFile, password, alias),
                    CertificateFactory.getInstance("X.509").generateCertificate(fis));
        }
    }

    @Test
    void deleteAlias() throws Exception {
        Path keystoreFile = tempFolder.resolve("delete-test.jks");
        Path certFile = createTestCertificateFile();

        char[] password = "changeit".toCharArray();
        String alias = "testcert";

        // First import a certificate
        service.importCertificate(keystoreFile.toFile(), "JKS", password, alias, certFile.toFile(), false, null);

        // Verify it exists
        KeyStore ks = KeyStore.getInstance("JKS");
        try (InputStream fis = Files.newInputStream(keystoreFile)) {
            ks.load(fis, password);
        }
        assertTrue(ks.containsAlias(alias), "Certificate should exist before deletion");

        // Delete the alias
        service.deleteAlias(keystoreFile.toFile(), "JKS", password, alias);

        // Verify it's gone
        try (InputStream fis = Files.newInputStream(keystoreFile)) {
            ks.load(fis, password);
        }
        assertFalse(ks.containsAlias(alias), "Certificate should not exist after deletion");
    }

    @Test
    void importNonExistentCertificate() {
        Path keystoreFile = tempFolder.resolve("test.jks");
        Path certFile = tempFolder.resolve("nonexistent.cer");
        assertThrows(
                Exception.class,
                () -> service.importCertificate(
                        keystoreFile.toFile(),
                        "JKS",
                        "changeit".toCharArray(),
                        "test",
                        certFile.toFile(),
                        false,
                        null));
    }

    @Test
    void importCertificateReplyForKeyPair() throws Exception {
        // This test simulates the scenario from issue #135:
        // 1. Generate a key pair
        // 2. Import a signed certificate to replace the self-signed certificate

        Path keystoreFile = tempFolder.resolve("keypair-test.jks");
        char[] password = "changeit".toCharArray();
        String alias = "localhost";

        // Step 1: Create a keystore with a key pair (private key + self-signed certificate)
        KeyStore ks = KeyStore.getInstance("JKS");
        ks.load(null, password);

        // Generate a key pair
        KeyPairGenerator keyGen = KeyPairGenerator.getInstance("RSA");
        keyGen.initialize(2048);
        KeyPair keyPair = keyGen.generateKeyPair();

        // Create a self-signed certificate
        X500Name subject = new X500Name("CN=localhost,OU=eng,O=apache.org");
        BigInteger serial = BigInteger.valueOf(System.currentTimeMillis());
        Date notBefore = new Date(System.currentTimeMillis() - 86400000L);
        Date notAfter = new Date(System.currentTimeMillis() + 86400000L * 365);

        X509v3CertificateBuilder certBuilder =
                new JcaX509v3CertificateBuilder(subject, serial, notBefore, notAfter, subject, keyPair.getPublic());

        ContentSigner signer = new JcaContentSignerBuilder("SHA256WithRSA").build(keyPair.getPrivate());
        X509CertificateHolder certHolder = certBuilder.build(signer);
        X509Certificate selfSignedCert = new JcaX509CertificateConverter().getCertificate(certHolder);

        // Store the key pair in the keystore
        Certificate[] chain = new Certificate[] {selfSignedCert};
        ks.setKeyEntry(alias, keyPair.getPrivate(), password, chain);

        // Save the keystore
        try (OutputStream fos = Files.newOutputStream(keystoreFile)) {
            ks.store(fos, password);
        }

        // Verify the keystore contains a key entry
        KeyStore verifyKs = KeyStore.getInstance("JKS");
        try (InputStream fis = Files.newInputStream(keystoreFile)) {
            verifyKs.load(fis, password);
        }
        assertTrue(verifyKs.isKeyEntry(alias), "Alias should be a key entry");
        assertNotNull(verifyKs.getKey(alias, password), "Private key should exist");

        // Step 2: Create a "signed" certificate (in reality another self-signed cert with different subject)
        // This simulates a CA-signed certificate
        X500Name signedSubject = new X500Name("CN=localhost,OU=signed,O=apache.org");
        BigInteger signedSerial = BigInteger.valueOf(System.currentTimeMillis() + 1);

        X509v3CertificateBuilder signedCertBuilder = new JcaX509v3CertificateBuilder(
                signedSubject, signedSerial, notBefore, notAfter, signedSubject, keyPair.getPublic());

        X509CertificateHolder signedCertHolder = signedCertBuilder.build(signer);
        X509Certificate signedCert = new JcaX509CertificateConverter().getCertificate(signedCertHolder);

        // Write signed certificate to file
        Path signedCertFile = tempFolder.resolve("signed-cert.pem");
        try (OutputStream fos = Files.newOutputStream(signedCertFile)) {
            fos.write("-----BEGIN CERTIFICATE-----\n".getBytes());
            fos.write(Base64.getMimeEncoder()
                    .encodeToString(signedCert.getEncoded())
                    .getBytes());
            fos.write("\n-----END CERTIFICATE-----\n".getBytes());
        }

        // Step 3: Import the signed certificate as a certificate reply
        // This should replace the certificate in the key pair without affecting the private key
        service.importCertificate(keystoreFile.toFile(), "JKS", password, alias, signedCertFile.toFile(), false, null);

        // Step 4: Verify the certificate was replaced but the private key is still there
        KeyStore finalKs = KeyStore.getInstance("JKS");
        try (InputStream fis = Files.newInputStream(keystoreFile)) {
            finalKs.load(fis, password);
        }

        assertTrue(finalKs.isKeyEntry(alias), "Alias should still be a key entry");
        assertNotNull(finalKs.getKey(alias, password), "Private key should still exist");

        Certificate[] finalChain = finalKs.getCertificateChain(alias);
        assertNotNull(finalChain, "Certificate chain should exist");
        assertTrue(finalChain.length > 0, "Certificate chain should not be empty");

        // Verify the certificate was actually replaced (check the subject DN)
        X509Certificate finalCert = (X509Certificate) finalChain[0];
        assertTrue(
                finalCert.getSubjectDN().toString().contains("OU=signed"),
                "Certificate should be the signed one, not the self-signed one");
    }

    private static Certificate loadCertificate(Path keystoreFile, char[] password, String alias) throws Exception {
        KeyStore ks = KeyStore.getInstance("JKS");
        try (InputStream fis = Files.newInputStream(keystoreFile)) {
            ks.load(fis, password);
        }
        return ks.getCertificate(alias);
    }

    /**
     * Creates a simple self-signed test certificate file using Bouncy Castle.
     */
    private Path createTestCertificateFile() throws Exception {
        Path certFile = tempFolder.resolve("test-cert.cer");

        // Generate a keypair
        KeyPairGenerator keyGen = KeyPairGenerator.getInstance("RSA");
        keyGen.initialize(2048);
        KeyPair keyPair = keyGen.generateKeyPair();

        // Create a self-signed certificate using Bouncy Castle
        X500Name issuer = new X500Name("CN=Test,O=Test,C=US");
        BigInteger serial = BigInteger.valueOf(System.currentTimeMillis());
        Date notBefore = new Date(System.currentTimeMillis() - 86400000L);
        Date notAfter = new Date(System.currentTimeMillis() + 86400000L * 365);

        X509v3CertificateBuilder certBuilder =
                new JcaX509v3CertificateBuilder(issuer, serial, notBefore, notAfter, issuer, keyPair.getPublic());

        ContentSigner signer = new JcaContentSignerBuilder("SHA256WithRSA").build(keyPair.getPrivate());
        X509CertificateHolder certHolder = certBuilder.build(signer);
        X509Certificate cert = new JcaX509CertificateConverter().getCertificate(certHolder);

        // Write certificate to PEM file
        try (OutputStream fos = Files.newOutputStream(certFile)) {
            fos.write("-----BEGIN CERTIFICATE-----\n".getBytes());
            fos.write(Base64.getMimeEncoder().encodeToString(cert.getEncoded()).getBytes());
            fos.write("\n-----END CERTIFICATE-----\n".getBytes());
        }

        return certFile;
    }
}
