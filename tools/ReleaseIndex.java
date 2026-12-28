import java.nio.file.*;
import java.security.*;
import java.util.HexFormat;

/** Usage: java ReleaseIndex.java TAG SOUNPAD_CODE SOUNPAD_VERSION SHARE_CODE SHARE_VERSION DIR */
class ReleaseIndex {
    public static void main(String[] args) throws Exception {
        Path dir=Path.of(args[5]);
        String tag=args[0];
        if(!tag.matches("v[0-9][a-zA-Z0-9.-]*"))throw new IllegalArgumentException("Invalid release tag");
        KeyStore store=KeyStore.getInstance(new java.io.File(System.getenv("APK_KEYSTORE")),System.getenv("APK_STORE_PASSWORD").toCharArray());
        String alias=System.getenv("APK_ALIAS");
        var key=(PrivateKey)store.getKey(alias,System.getenv("APK_KEY_PASSWORD").toCharArray());
        var cert=store.getCertificate(alias);
        var hex=HexFormat.of();
        var hash=MessageDigest.getInstance("SHA-256");
        var payload=new StringBuilder(tag).append("\n");
        for(int i=0;i<2;i++){
            String version=args[2+i*2];
            String name=(i==0?"735-Sounpad-":"735-Share-")+version+".apk";
            var bytes=Files.readAllBytes(dir.resolve(name));
            payload.append(i==0?"az.mintess.soundpad735":"az.mintess.share735").append(" ")
                .append(Integer.parseInt(args[1+i*2])).append(" ").append(version).append(" ")
                .append(bytes.length).append(" ").append(hex.formatHex(hash.digest(bytes))).append("\n");
        }
        var sig=Signature.getInstance("SHA256withRSA");
        sig.initSign(key);
        sig.update(payload.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
        Files.writeString(dir.resolve("updates.txt"),payload.toString()+hex.formatHex(sig.sign())+"\n");
        System.out.println(hex.formatHex(hash.digest(cert.getEncoded())));
    }
}
