package com.vj.signing;

import com.android.apksig.ApkSigner;
import com.android.apksig.ApkVerifier;
import java.io.*;
import java.security.*;
import java.security.cert.X509Certificate;
import java.util.*;

/** Local use only. The private key never enters the application or the CI workspace. */
public final class LocalSigner {
    public static void main(String[] args) throws Exception {
        if(args.length!=3)throw new IllegalArgumentException("Expected input.apk output.apk private.p12");
        File source=new File(args[0]),target=new File(args[1]);
        if(!source.isFile() || target.exists())throw new IOException("Missing input or output exists");
        Console console=System.console();
        char[] pass=console!=null?console.readPassword("Keystore password: "):
            new BufferedReader(new InputStreamReader(System.in)).readLine().toCharArray();
        KeyStore ks=KeyStore.getInstance("PKCS12");
        PrivateKey key;
        try{
            try(InputStream in=new FileInputStream(args[2])){ks.load(in,pass);}
            key=(PrivateKey)ks.getKey("vj-local",pass);
        }finally{Arrays.fill(pass,'\0');}
        X509Certificate cert=(X509Certificate)ks.getCertificate("vj-local");
        cert.checkValidity();
        ApkSigner.SignerConfig config=new ApkSigner.SignerConfig.Builder("vj-local",key,List.of(cert)).build();
        new ApkSigner.Builder(List.of(config))
            .setInputApk(source).setOutputApk(target)
            .setV1SigningEnabled(false).setV2SigningEnabled(true).setV3SigningEnabled(true)
            .setV4SigningEnabled(false).setOtherSignersSignaturesPreserved(false)
            .build().sign();
        ApkVerifier.Result result=new ApkVerifier.Builder(target).build().verify();
        if(!result.isVerified() || !result.getSignerCertificates().equals(List.of(cert))){
            throw new GeneralSecurityException("APK signature check failed "+result.getErrors());
        }
        System.out.println("Verified APK "+target.getName()+" with signer SHA-256 "+
            HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(cert.getEncoded())));
    }
}
