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
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.cert.X509Certificate;
import java.util.Base64;
import java.util.Date;

import org.apache.maven.plugin.MojoExecutionException;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x509.CRLReason;
import org.bouncycastle.cert.X509v2CRLBuilder;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.codehaus.mojo.keytool.services.LogCapture.captureLog;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for PrintService.
 */
public class PrintServiceTest {

    @TempDir
    public Path tempFolder;

    private PrintService printService;
    private CertificateGenerationService certGenService;

    @BeforeEach
    void setUp() {
        printService = new PrintService();
        certGenService = new CertificateGenerationService();
    }

    @Test
    void printCertificateFromFile() throws Exception {
        // Create a test certificate
        Path keystoreFile = tempFolder.resolve("test.jks");
        Path certFile = tempFolder.resolve("cert.pem");
        char[] password = "changeit".toCharArray();

        // Generate keypair
        certGenService.generateKeyPair(
                keystoreFile.toFile(),
                "JKS",
                password,
                "testkey",
                "RSA",
                2048,
                "SHA256WithRSA",
                "CN=Print Test,O=Test,C=US",
                90,
                password,
                null);

        // Export certificate
        KeyStore ks = KeyStore.getInstance("JKS");
        try (InputStream fis = Files.newInputStream(keystoreFile)) {
            ks.load(fis, password);
        }
        X509Certificate cert = (X509Certificate) ks.getCertificate("testkey");
        try (OutputStream fos = Files.newOutputStream(certFile)) {
            fos.write("-----BEGIN CERTIFICATE-----\n".getBytes());
            fos.write(Base64.getMimeEncoder().encode(cert.getEncoded()));
            fos.write("\n-----END CERTIFICATE-----\n".getBytes());
        }

        String log = captureLog(() -> printService.printCertificate(certFile.toFile(), null, null, false));

        assertTrue(log.contains("CN=Print Test"), log);
        assertTrue(log.contains(cert.getSerialNumber().toString(16)), log);
    }

    @Test
    void printCertificateRejectsServerWithoutPort() {
        MojoExecutionException e = assertThrows(
                MojoExecutionException.class, () -> printService.printCertificate(null, null, "server.invalid", false));
        assertTrue(e.getCause().getMessage().contains("server.invalid"), e.getCause()::getMessage);
    }

    @Test
    void printCertificateRequest() throws Exception {
        // Create a test CSR
        Path keystoreFile = tempFolder.resolve("csr-test.jks");
        Path csrFile = tempFolder.resolve("test.csr");
        char[] password = "changeit".toCharArray();

        // Generate keypair and CSR
        certGenService.generateKeyPair(
                keystoreFile.toFile(),
                "JKS",
                password,
                "csrkey",
                "RSA",
                2048,
                "SHA256WithRSA",
                "CN=CSR Print Test,O=Test,C=US",
                90,
                password,
                null);

        certGenService.generateCertificateRequest(
                keystoreFile.toFile(),
                "JKS",
                password,
                "csrkey",
                password,
                "CN=CSR Print Test,O=Test,C=US",
                "SHA256WithRSA",
                csrFile.toFile(),
                null);

        String log = captureLog(() -> printService.printCertificateRequest(csrFile.toFile()));

        assertTrue(log.contains("PEM"), log);
        assertTrue(log.contains(Files.size(csrFile) + " bytes"), log);
    }

    @Test
    void printCRLFile() throws Exception {
        KeyPairGenerator keyGen = KeyPairGenerator.getInstance("RSA");
        keyGen.initialize(2048);
        Date now = new Date();
        X509v2CRLBuilder builder = new X509v2CRLBuilder(new X500Name("CN=CRL Test"), now);
        builder.addCRLEntry(BigInteger.ONE, now, CRLReason.keyCompromise);
        Path crlFile = tempFolder.resolve("test.crl");
        Files.write(
                crlFile,
                builder.build(new JcaContentSignerBuilder("SHA256WithRSA")
                                .build(keyGen.generateKeyPair().getPrivate()))
                        .getEncoded());

        String log = captureLog(() -> printService.printCRLFile(crlFile.toFile()));

        assertTrue(log.contains("CN=CRL Test"), log);
        assertTrue(log.contains("revoked certificates: 1"), log);
    }

    @Test
    void printCRLFileRejectsInvalidContent() throws Exception {
        Path crlFile = Files.write(tempFolder.resolve("invalid.crl"), new byte[] {0x30, 0x03, 0x02, 0x01, 0x00});

        assertThrows(MojoExecutionException.class, () -> printService.printCRLFile(crlFile.toFile()));
    }

    @Test
    void printCertificateNonExistentFile() {
        Path nonExistent = tempFolder.resolve("nonexistent.pem");
        assertThrows(Exception.class, () -> printService.printCertificate(nonExistent.toFile(), null, null, false));
    }

    @Test
    void printCertificateRequestNonExistentFile() {
        Path nonExistent = tempFolder.resolve("nonexistent.csr");
        assertThrows(Exception.class, () -> printService.printCertificateRequest(nonExistent.toFile()));
    }

    @Test
    void printCRLFileNonExistent() {
        Path nonExistent = tempFolder.resolve("nonexistent.crl");
        assertThrows(Exception.class, () -> printService.printCRLFile(nonExistent.toFile()));
    }

    @Test
    void printCertificateNoSource() {
        assertThrows(
                Exception.class,
                () ->
                        // Should throw when neither file nor SSL server is provided
                        printService.printCertificate(null, null, null, false));
    }
}
