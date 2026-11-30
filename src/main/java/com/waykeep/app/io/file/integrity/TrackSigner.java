package com.waykeep.app.io.file.integrity;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyInfo;
import android.security.keystore.KeyProperties;

import com.waykeep.app.io.file.integrity.KMZManifest.Manifest;

import org.json.JSONObject;

import java.security.KeyFactory;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.cert.Certificate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

/**
 * Signs the exact bytes of a {@link Manifest} and produces the {@code attestation.json} payload.
 * The Keystore work sits behind {@link SigningBackend} so JVM tests can inject a fake and never
 * load Android classes. Plausibility is deliberately absent here: it lives in the signed manifest.
 */
public final class TrackSigner {

    private static final int FORMAT_VERSION = 1;

    // Exact value of KeyProperties.SIGNATURE_ALGORITHM_ECDSA_P256_WITH_SHA256. API 37 removed both
    // that constant and KeyGenParameterSpec.Builder.setSignatureAlgorithm; the digest restriction
    // below authorises SHA256withECDSA, and Signature.getInstance pins the algorithm at use time.
    private static final String SIGNATURE_ALGORITHM_ECDSA_P256_WITH_SHA256 = "SHA256withECDSA";

    /** Injected so pure-JVM tests never touch Android Keystore. */
    @FunctionalInterface
    public interface SigningBackend {
        Signed sign(byte[] manifestBytes) throws SigningException;
    }

    public static class SigningException extends Exception {
        private static final long serialVersionUID = 1L;

        public SigningException(String message) {
            super(message);
        }

        public SigningException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    /** The data a verifier needs; every string is already base64-encoded. */
    public record Signed(String signatureBase64, String publicKeyBase64,
                         List<String> certificateChainBase64, boolean hardwareBacked,
                         String attestedAt) {
    }

    private final SigningBackend backend;

    public TrackSigner(SigningBackend backend) {
        this.backend = backend;
    }

    /** Factory for the real, hardware-backed Android Keystore signer. */
    public static TrackSigner android(Context context) {
        return new TrackSigner(new AndroidSigningBackend(context.getApplicationContext()));
    }

    /** Serialises the backend's signature over {@code manifest.bytes()} into attestation.json. */
    public String attest(Manifest manifest, String appVersion) throws SigningException {
        Signed signed = backend.sign(manifest.bytes());
        List<String> chain = signed.certificateChainBase64();
        StringBuilder json = new StringBuilder("{\"formatVersion\":").append(FORMAT_VERSION)
                .append(",\"signature\":").append(JSONObject.quote(signed.signatureBase64()))
                .append(",\"publicKey\":").append(JSONObject.quote(signed.publicKeyBase64()))
                .append(",\"certificateChain\":[");
        for (int i = 0; i < chain.size(); i++) {
            if (i > 0) {
                json.append(',');
            }
            json.append(JSONObject.quote(chain.get(i)));
        }
        return json.append("],\"appVersion\":").append(JSONObject.quote(appVersion))
                .append(",\"attestedAt\":").append(JSONObject.quote(signed.attestedAt()))
                .append(",\"hardwareBacked\":").append(signed.hardwareBacked())
                .append('}').toString();
    }

    private static final class AndroidSigningBackend implements SigningBackend {
        private final String aliasPrefix;

        AndroidSigningBackend(Context context) {
            this.aliasPrefix = "waykeep-kmz-" + context.getPackageName() + "-";
        }

        @Override
        public Signed sign(byte[] manifestBytes) throws SigningException {
            String alias = aliasPrefix + UUID.randomUUID();
            KeyStore keyStore = null;
            boolean generated = false;
            try {
                keyStore = KeyStore.getInstance("AndroidKeyStore");
                keyStore.load(null);

                // One key per export: the challenge binds the attestation certificate to these bytes.
                KeyPairGenerator generator = KeyPairGenerator.getInstance(
                        KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore");
                generator.initialize(new KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN)
                        .setKeySize(256)
                        .setDigests(KeyProperties.DIGEST_SHA256)
                        .setAttestationChallenge(sha256(manifestBytes))
                        .build());
                generator.generateKeyPair();
                generated = true;

                PrivateKey privateKey = (PrivateKey) keyStore.getKey(alias, null);
                KeyInfo info = KeyFactory.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore")
                        .getKeySpec(privateKey, KeyInfo.class);
                if (!info.isInsideSecureHardware()) {
                    throw new SigningException("Keystore key is not hardware-backed");
                }

                Signature signer = Signature.getInstance(SIGNATURE_ALGORITHM_ECDSA_P256_WITH_SHA256);
                signer.initSign(privateKey);
                signer.update(manifestBytes);
                String signature = Base64.getEncoder().encodeToString(signer.sign());

                Certificate[] chain = keyStore.getCertificateChain(alias);
                if (chain == null || chain.length == 0) {
                    throw new SigningException("Keystore returned no certificate chain");
                }
                List<String> chainBase64 = new ArrayList<>(chain.length);
                for (Certificate certificate : chain) {
                    chainBase64.add(Base64.getEncoder().encodeToString(certificate.getEncoded()));
                }
                String publicKey = Base64.getEncoder().encodeToString(chain[0].getPublicKey().getEncoded());

                return new Signed(signature, publicKey, chainBase64, true, Instant.now().toString());
            } catch (SigningException e) {
                throw e;
            } catch (Exception | LinkageError e) {
                throw new SigningException("Keystore signing failed", e);
            } finally {
                if (generated) {
                    try {
                        keyStore.deleteEntry(alias);
                    } catch (Exception ignored) {
                        // Best effort: the returned chain and public key outlive the key pair.
                    }
                }
            }
        }
    }

    private static byte[] sha256(byte[] bytes) throws NoSuchAlgorithmException {
        return MessageDigest.getInstance("SHA-256").digest(bytes);
    }
}
