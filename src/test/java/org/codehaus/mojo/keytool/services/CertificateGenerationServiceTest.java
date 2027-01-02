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
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests for CertificateGenerationService.
 */
public class CertificateGenerationServiceTest {

    @TempDir
    public Path tempFolder;

    private CertificateGenerationService service;

    @BeforeEach
    void setUp() {
        service = new CertificateGenerationService();
    }

    @Test
    void generateKeyPairRSA() throws Exception {
        Path keystoreFile = tempFolder.resolve("keypair-rsa.jks");
        char[] password = "changeit".toCharArray();

        service.generateKeyPair(
                keystoreFile.toFile(),
                "JKS",
                password,
                "testkey",
                "RSA",
                2048,
                "SHA256WithRSA",
                "CN=Test,O=Test,C=US",
                90,
                password,
                null);

        // Verify keystore was created
        assertTrue(Files.exists(keystoreFile), "Keystore should exist");

        KeyStore ks = KeyStore.getInstance("JKS");
        try (InputStream fis = Files.newInputStream(keystoreFile)) {
            ks.load(fis, password);
        }

        assertTrue(ks.containsAlias("testkey"), "Key should exist in keystore");
        assertNotNull(ks.getCertificate("testkey"), "Should have certificate");
        assertNotNull(ks.getKey("testkey", password), "Should have private key");
    }

    @Test
    void generateKeyPairWithoutKeyPasswordUsesStorePassword() throws Exception {
        // like keytool: without a key password, the key is protected with the store password; JKS refuses null
        Path keystoreFile = tempFolder.resolve("keypair-no-keypass.jks");
        char[] password = "changeit".toCharArray();

        service.generateKeyPair(
                keystoreFile.toFile(),
                "JKS",
                password,
                "testkey",
                "RSA",
                2048,
                "SHA256WithRSA",
                "CN=Test,O=Test,C=US",
                90,
                null,
                null);

        KeyStore ks = KeyStore.getInstance("JKS");
        try (InputStream fis = Files.newInputStream(keystoreFile)) {
            ks.load(fis, password);
        }
        assertNotNull(ks.getKey("testkey", password), "Key should be protected with the store password");
    }

    @Test
    void generateKeyPairDSA() throws Exception {
        Path keystoreFile = tempFolder.resolve("keypair-dsa.jks");
        char[] password = "changeit".toCharArray();

        service.generateKeyPair(
                keystoreFile.toFile(),
                "JKS",
                password,
                "dsakey",
                "DSA",
                1024,
                "SHA256WithDSA",
                "CN=DSA Test,O=Test,C=US",
                30,
                password,
                null);

        // Verify keystore was created
        assertTrue(Files.exists(keystoreFile), "Keystore should exist");

        KeyStore ks = KeyStore.getInstance("JKS");
        try (InputStream fis = Files.newInputStream(keystoreFile)) {
            ks.load(fis, password);
        }

        assertTrue(ks.containsAlias("dsakey"), "Key should exist");
        assertNotNull(ks.getCertificate("dsakey"), "Should have certificate");
    }

    @Test
    void generateKeyPairWithExtensions() throws Exception {
        Path keystoreFile = tempFolder.resolve("keypair-ext.jks");
        char[] password = "changeit".toCharArray();

        service.generateKeyPair(
                keystoreFile.toFile(),
                "JKS",
                password,
                "extkey",
                "RSA",
                2048,
                "SHA256WithRSA",
                "CN=Test With Extensions,O=Test,C=US",
                365,
                password,
                Arrays.asList("bc:c", "ku:c=digitalSignature,keyEncipherment"));

        // Verify keystore was created
        assertTrue(Files.exists(keystoreFile), "Keystore should exist");

        KeyStore ks = KeyStore.getInstance("JKS");
        try (InputStream fis = Files.newInputStream(keystoreFile)) {
            ks.load(fis, password);
        }

        assertTrue(ks.containsAlias("extkey"), "Key should exist");
        assertNotNull(ks.getCertificate("extkey"), "Should have certificate");

        // Verify extensions are present
        X509Certificate cert = (X509Certificate) ks.getCertificate("extkey");

        // Check Basic Constraints extension (bc:c)
        assertNotNull(cert.getBasicConstraints(), "Basic Constraints extension should be present");
        assertTrue(cert.getCriticalExtensionOIDs().contains("2.5.29.19"), "Basic Constraints should be critical");

        // Check Key Usage extension (ku:c=digitalSignature,keyEncipherment)
        boolean[] keyUsage = cert.getKeyUsage();
        assertNotNull(keyUsage, "Key Usage extension should be present");
        assertTrue(cert.getCriticalExtensionOIDs().contains("2.5.29.15"), "Key Usage should be critical");
        assertTrue(keyUsage[0], "digitalSignature should be set");
        assertTrue(keyUsage[2], "keyEncipherment should be set");
    }

    @Test
    void generateCertificateRequest() throws Exception {
        // First create a keypair
        Path keystoreFile = tempFolder.resolve("csr.jks");
        Path csrFile = tempFolder.resolve("request.csr");
        char[] password = "changeit".toCharArray();

        service.generateKeyPair(
                keystoreFile.toFile(),
                "JKS",
                password,
                "csrkey",
                "RSA",
                2048,
                "SHA256WithRSA",
                "CN=CSR Test,O=Test,C=US",
                90,
                password,
                null);

        // Generate CSR
        service.generateCertificateRequest(
                keystoreFile.toFile(),
                "JKS",
                password,
                "csrkey",
                password,
                "CN=CSR Test,O=Test,C=US",
                "SHA256WithRSA",
                csrFile.toFile(),
                null);

        // Verify CSR file was created
        assertTrue(Files.exists(csrFile), "CSR file should exist");
        assertTrue(Files.size(csrFile) > 0, "CSR file should not be empty");

        // Verify it contains PEM header
        String content = new String(Files.readAllBytes(csrFile));
        assertTrue(content.contains("BEGIN") && content.contains("REQUEST"), "CSR should contain BEGIN marker");
    }

    @Test
    void generateCertificate() throws Exception {
        // First create a keypair and CSR
        Path keystoreFile = tempFolder.resolve("cert.jks");
        Path csrFile = tempFolder.resolve("request.csr");
        Path certFile = tempFolder.resolve("certificate.cer");
        char[] password = "changeit".toCharArray();

        service.generateKeyPair(
                keystoreFile.toFile(),
                "JKS",
                password,
                "certkey",
                "RSA",
                2048,
                "SHA256WithRSA",
                "CN=Cert Test,O=Test,C=US",
                90,
                password,
                null);

        service.generateKeyPair(
                keystoreFile.toFile(),
                "JKS",
                password,
                "cakey",
                "RSA",
                2048,
                "SHA256WithRSA",
                "CN=Test CA",
                90,
                password,
                null);

        service.generateCertificateRequest(
                keystoreFile.toFile(),
                "JKS",
                password,
                "certkey",
                password,
                "CN=Cert Test,O=Test,C=US",
                "SHA256WithRSA",
                csrFile.toFile(),
                null);

        // Generate certificate from CSR, signed with the other key
        service.generateCertificate(
                keystoreFile.toFile(),
                "JKS",
                password,
                "cakey",
                password,
                csrFile.toFile(),
                certFile.toFile(),
                "CN=Cert Test,O=Test,C=US",
                30,
                "SHA256WithRSA",
                false,
                null);

        KeyStore ks = KeyStore.getInstance("JKS");
        try (InputStream fis = Files.newInputStream(keystoreFile)) {
            ks.load(fis, password);
        }
        X509Certificate cert;
        try (InputStream fis = Files.newInputStream(certFile)) {
            cert = (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(fis);
        }
        X509Certificate ca = (X509Certificate) ks.getCertificate("cakey");
        assertEquals(
                ks.getCertificate("certkey").getPublicKey(),
                cert.getPublicKey(),
                "Certificate should carry the key of the request");
        assertEquals(ca.getSubjectX500Principal(), cert.getIssuerX500Principal());
        assertEquals(
                TimeUnit.DAYS.toMillis(30),
                cert.getNotAfter().getTime() - cert.getNotBefore().getTime());
        cert.verify(ca.getPublicKey());
    }

    @Test
    void generateCertificateNamesMissingRequestFile() throws Exception {
        Path keystoreFile = tempFolder.resolve("cert.jks");
        Path missingCsr = tempFolder.resolve("missing.csr");
        char[] password = "changeit".toCharArray();

        service.generateKeyPair(
                keystoreFile.toFile(),
                "JKS",
                password,
                "certkey",
                "RSA",
                2048,
                "SHA256WithRSA",
                "CN=Cert Test,O=Test,C=US",
                90,
                password,
                null);

        Exception e = assertThrows(
                Exception.class,
                () -> service.generateCertificate(
                        keystoreFile.toFile(),
                        "JKS",
                        password,
                        "certkey",
                        password,
                        missingCsr.toFile(),
                        tempFolder.resolve("out.cer").toFile(),
                        "CN=Cert Test,O=Test,C=US",
                        30,
                        "SHA256WithRSA",
                        false,
                        null));
        assertTrue(e.getMessage().endsWith("No such file: " + missingCsr), e.getMessage());
    }

    @Test
    void generateCertificateNamesRequestDirectory() throws Exception {
        Path keystoreFile = tempFolder.resolve("cert.jks");
        char[] password = "changeit".toCharArray();

        service.generateKeyPair(
                keystoreFile.toFile(),
                "JKS",
                password,
                "certkey",
                "RSA",
                2048,
                "SHA256WithRSA",
                "CN=Cert Test,O=Test,C=US",
                90,
                password,
                null);

        Exception e = assertThrows(
                Exception.class,
                () -> service.generateCertificate(
                        keystoreFile.toFile(),
                        "JKS",
                        password,
                        "certkey",
                        password,
                        tempFolder.toFile(),
                        tempFolder.resolve("out.cer").toFile(),
                        "CN=Cert Test,O=Test,C=US",
                        30,
                        "SHA256WithRSA",
                        false,
                        null));
        assertTrue(e.getMessage().endsWith(tempFolder + " is a directory"), e.getMessage());
    }

    @Test
    void generateCertificateRequestNonExistentAlias() throws Exception {
        Path keystoreFile = tempFolder.resolve("empty.jks");
        Path csrFile = tempFolder.resolve("request.csr");
        char[] password = "changeit".toCharArray();
        KeyStore ks = KeyStore.getInstance("JKS");
        ks.load(null, password);
        try (OutputStream fos = Files.newOutputStream(keystoreFile)) {
            ks.store(fos, password);
        }
        assertThrows(
                Exception.class,
                () ->
                        // Try to generate CSR for non-existent alias
                        service.generateCertificateRequest(
                                keystoreFile.toFile(),
                                "JKS",
                                password,
                                "nonexistent",
                                password,
                                "CN=Test",
                                "SHA256WithRSA",
                                csrFile.toFile(),
                                null));
    }
}
