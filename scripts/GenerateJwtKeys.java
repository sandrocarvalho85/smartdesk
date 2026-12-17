import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclEntryFlag;
import java.nio.file.attribute.AclEntryPermission;
import java.nio.file.attribute.AclEntryType;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.KeyFactory;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.EnumSet;
import java.util.List;

public class GenerateJwtKeys {
    public static void main(String[] args) throws Exception {
        Path directory = Path.of(System.getProperty("user.home"), ".smartdesk", "keys");
        Path privateFile = directory.resolve("private.pem");
        Path publicFile = directory.resolve("public.pem");
        if (args.length == 0) {
            Files.createDirectories(directory.getParent());
            // Create a fresh directory only. Never replace an existing key pair.
            if (Files.getFileStore(directory.getParent()).supportsFileAttributeView("posix")) {
                Files.createDirectory(directory, PosixFilePermissions.asFileAttribute(
                        PosixFilePermissions.fromString("rwx------")));
            } else {
                Files.createDirectory(directory);
                var acl = Files.getFileAttributeView(directory, AclFileAttributeView.class);
                var owner = AclEntry.newBuilder().setType(AclEntryType.ALLOW)
                        .setPrincipal(acl.getOwner())
                        .setPermissions(EnumSet.allOf(AclEntryPermission.class))
                        .setFlags(AclEntryFlag.FILE_INHERIT, AclEntryFlag.DIRECTORY_INHERIT)
                        .build();
                acl.setAcl(List.of(owner));
            }
            var generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(3072);
            var pair = generator.generateKeyPair();
            writePem(privateFile, "PRIVATE KEY", pair.getPrivate().getEncoded());
            writePem(publicFile, "PUBLIC KEY", pair.getPublic().getEncoded());
        } else if (args.length != 1 || !args[0].equals("--verify")) {
            throw new IllegalArgumentException("Expected no arguments or --verify");
        }

        var factory = KeyFactory.getInstance("RSA");
        var privateKey = factory.generatePrivate(new PKCS8EncodedKeySpec(readPem(privateFile)));
        var publicKey = factory.generatePublic(new X509EncodedKeySpec(readPem(publicFile)));
        var signature = Signature.getInstance("SHA256withRSA");
        signature.initSign(privateKey);
        signature.update((byte) 1);
        byte[] signed = signature.sign();
        signature.initVerify(publicKey);
        signature.update((byte) 1);
        if (!signature.verify(signed)) {
            throw new IllegalStateException("Key pair verification failed");
        }
        signature.update((byte) 2);
        if (signature.verify(signed)) {
            throw new IllegalStateException("Modified message was accepted");
        }
        System.out.println("RSA signature verified and modified message rejected: " + directory);
    }

    private static void writePem(Path file, String label, byte[] bytes) throws Exception {
        String encoded = Base64.getMimeEncoder(64, new byte[]{'\n'}).encodeToString(bytes);
        Files.writeString(file, "-----BEGIN " + label + "-----\n" + encoded
                + "\n-----END " + label + "-----\n", StandardOpenOption.CREATE_NEW);
    }

    private static byte[] readPem(Path file) throws Exception {
        var lines = Files.readAllLines(file);
        return Base64.getDecoder().decode(String.join("", lines.subList(1, lines.size() - 1)));
    }
}
