import java.security.KeyStore
import java.security.cert.X509Certificate

File keystoreFile = new File(basedir, "target/keystore.jks")
assert keystoreFile.exists() : "Keystore file was not created"

KeyStore keystore = KeyStore.getInstance("JKS")
keystoreFile.withInputStream { is -> keystore.load(is, "secret".toCharArray()) }

X509Certificate cert = (X509Certificate) keystore.getCertificate("test-alias")
assert cert != null : "Certificate with alias 'test-alias' should exist"

// subjectAlternativeName entries are [type, value]; type 2 is dNSName
def sans = cert.getSubjectAlternativeNames()
assert sans != null : "Certificate should carry a subjectAlternativeName extension from <exts>"
assert sans.any { it[0] == 2 && it[1] == "example.com" } : "SAN should contain dns:example.com but was ${sans}"

return true
