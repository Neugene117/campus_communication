package campus.server;

import java.io.*;
import java.math.BigInteger;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.security.cert.*;
import java.text.SimpleDateFormat;
import java.util.*;

final class SelfSignedCertificate {
    static final char[] PASSWORD = "campus-connect".toCharArray();
    private static final String ALIAS = "campus";

    private SelfSignedCertificate() {
    }

    static KeyStore loadOrCreate(Path file, List<String> names, List<String> addresses) throws GeneralSecurityException, IOException {
        KeyStore ks = KeyStore.getInstance("PKCS12");
        if (Files.isRegularFile(file)) {
            try (InputStream in = Files.newInputStream(file)) {
                ks.load(in, PASSWORD);
                if (ks.isKeyEntry(ALIAS)) {
                    X509Certificate c = (X509Certificate) ks.getCertificate(ALIAS);
                    c.checkValidity(new Date(System.currentTimeMillis() + 30L * 86_400_000L));
                    if (coversNames(c, names)) return ks;
                }
            } catch (CertificateExpiredException | CertificateNotYetValidException e) {
            }
        }
        KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
        gen.initialize(2048);
        KeyPair keys = gen.generateKeyPair();
        X509Certificate cert = create(keys, names, addresses);
        ks.load(null, null);
        ks.setKeyEntry(ALIAS, keys.getPrivate(), PASSWORD, new java.security.cert.Certificate[]{cert});
        Files.createDirectories(file.toAbsolutePath().getParent());
        try (OutputStream out = Files.newOutputStream(file)) {
            ks.store(out, PASSWORD);
        }
        return ks;
    }

    /** True when every name (for example a newly configured ines.ne) is in the certificate; otherwise a new one is made. */
    private static boolean coversNames(X509Certificate c, List<String> names) {
        try {
            Set<String> inside = new HashSet<>();
            Collection<List<?>> alt = c.getSubjectAlternativeNames();
            if (alt != null) for (List<?> entry : alt) if (entry.size() > 1 && Integer.valueOf(2).equals(entry.get(0))) inside.add(String.valueOf(entry.get(1)).toLowerCase(Locale.ROOT));
            for (String n : names) if (!n.isBlank() && !inside.contains(n.toLowerCase(Locale.ROOT))) return false;
            return true;
        } catch (CertificateParsingException e) {
            return true;
        }
    }

    private static X509Certificate create(KeyPair keys, List<String> names, List<String> addresses) throws GeneralSecurityException {
        byte[] algorithm = seq(oid("1.2.840.113549.1.1.11"), new byte[]{0x05, 0x00});
        byte[] name = seq(set(seq(oid("2.5.4.3"), tlv(0x0c, "Campus Connect".getBytes(StandardCharsets.UTF_8)))));
        long now = System.currentTimeMillis();
        byte[] validity = seq(time(new Date(now - 86_400_000L)), time(new Date(now + 3650L * 86_400_000L)));
        ByteArrayOutputStream san = new ByteArrayOutputStream();
        for (String n : names) if (!n.isBlank()) san.writeBytes(tlv(0x82, n.getBytes(StandardCharsets.US_ASCII)));
        for (String a : addresses) {
            try {
                san.writeBytes(tlv(0x87, InetAddress.getByName(a).getAddress()));
            } catch (Exception ignored) {
            }
        }
        byte[] extensions = tlv(0xa3, seq(
                seq(oid("2.5.29.17"), tlv(0x04, seq(san.toByteArray()))),
                seq(oid("2.5.29.37"), tlv(0x04, seq(oid("1.3.6.1.5.5.7.3.1"))))));
        byte[] serial = tlv(0x02, new BigInteger(63, new SecureRandom()).add(BigInteger.ONE).toByteArray());
        byte[] tbs = seq(tlv(0xa0, tlv(0x02, new byte[]{2})), serial, algorithm, name, validity, name, keys.getPublic().getEncoded(), extensions);
        Signature signer = Signature.getInstance("SHA256withRSA");
        signer.initSign(keys.getPrivate());
        signer.update(tbs);
        byte[] signature = signer.sign();
        byte[] bits = new byte[signature.length + 1];
        System.arraycopy(signature, 0, bits, 1, signature.length);
        byte[] der = seq(tbs, algorithm, tlv(0x03, bits));
        return (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(der));
    }

    private static byte[] tlv(int tag, byte[] value) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(tag);
        int n = value.length;
        if (n < 128) out.write(n);
        else if (n < 256) {
            out.write(0x81);
            out.write(n);
        } else if (n < 65536) {
            out.write(0x82);
            out.write(n >> 8);
            out.write(n);
        } else {
            out.write(0x83);
            out.write(n >> 16);
            out.write(n >> 8);
            out.write(n);
        }
        out.writeBytes(value);
        return out.toByteArray();
    }

    private static byte[] seq(byte[]... parts) {
        return tlv(0x30, concat(parts));
    }

    private static byte[] set(byte[]... parts) {
        return tlv(0x31, concat(parts));
    }

    private static byte[] concat(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] p : parts) out.writeBytes(p);
        return out.toByteArray();
    }

    private static byte[] oid(String dotted) {
        String[] p = dotted.split("\\.");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(Integer.parseInt(p[0]) * 40 + Integer.parseInt(p[1]));
        for (int i = 2; i < p.length; i++) {
            long v = Long.parseLong(p[i]);
            byte[] tmp = new byte[10];
            int k = 0;
            do {
                tmp[k++] = (byte) (v & 0x7f);
                v >>= 7;
            } while (v > 0);
            for (int j = k - 1; j >= 0; j--) out.write(tmp[j] | (j > 0 ? 0x80 : 0));
        }
        return tlv(0x06, out.toByteArray());
    }

    private static byte[] time(Date d) {
        SimpleDateFormat f = new SimpleDateFormat("yyMMddHHmmss'Z'");
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        return tlv(0x17, f.format(d).getBytes(StandardCharsets.US_ASCII));
    }
}
