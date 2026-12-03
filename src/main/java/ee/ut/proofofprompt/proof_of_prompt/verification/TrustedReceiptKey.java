package ee.ut.proofofprompt.proof_of_prompt.verification;

import java.io.ByteArrayInputStream;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.spec.X509EncodedKeySpec;

public final class TrustedReceiptKey {
    private TrustedReceiptKey() {}

    public static PublicKey read(byte[] encoded) throws Exception {
        try {
            return CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(encoded)).getPublicKey();
        } catch (CertificateException notCertificate) {
            return KeyFactory.getInstance("Ed25519").generatePublic(new X509EncodedKeySpec(encoded));
        }
    }
}
