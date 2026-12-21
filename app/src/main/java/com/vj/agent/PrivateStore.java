package com.vj.agent;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** App-private authenticated encryption. Key material stays in Android Keystore. */
final class PrivateStore {
    static final String FILE="vj_private_vault";
    static final String ALIAS="vj_agent_aes_v1";
    private static SecretKey key() throws Exception {
        KeyStore store=KeyStore.getInstance("AndroidKeyStore");store.load(null);
        if(store.containsAlias(ALIAS))return (SecretKey)store.getKey(ALIAS,null);
        KeyGenerator generator=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).setRandomizedEncryptionRequired(true).build());
        return generator.generateKey();
    }
    static synchronized boolean put(Context context,String name,String value){
        try{
            Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE,key());c.updateAAD(name.getBytes(StandardCharsets.UTF_8));
            byte[] encrypted=c.doFinal(value.getBytes(StandardCharsets.UTF_8));
            String blob="v1:"+Base64.encodeToString(c.getIV(),Base64.NO_WRAP)+":"+Base64.encodeToString(encrypted,Base64.NO_WRAP);
            return context.getSharedPreferences(FILE,Context.MODE_PRIVATE).edit().putString(name,blob).commit();
        }catch(Exception e){return false;} // fail closed; never fall back to plaintext
    }
    static synchronized String get(Context context,String name,String fallback){
        try{
            String blob=context.getSharedPreferences(FILE,Context.MODE_PRIVATE).getString(name,null);
            if(blob==null)return fallback;
            String[] parts=blob.split(":",3);if(parts.length!=3||!parts[0].equals("v1"))return fallback;
            byte[] iv=Base64.decode(parts[1],Base64.NO_WRAP);
            Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,iv));
            c.updateAAD(name.getBytes(StandardCharsets.UTF_8));
            return new String(c.doFinal(Base64.decode(parts[2],Base64.NO_WRAP)),StandardCharsets.UTF_8);
        }catch(Exception e){return fallback;}
    }
    static synchronized String migrate(Context ctx,SharedPreferences old,String oldName,String name,String fallback){
        if(old.contains(oldName)){
            try{
                String legacy=old.getString(oldName,fallback);
                if(!ctx.getSharedPreferences(FILE,Context.MODE_PRIVATE).contains(name)&&!put(ctx,name,legacy))return fallback;
                if(!old.edit().remove(oldName).commit())return fallback;
            }catch(Exception e){return fallback;}
        }
        return get(ctx,name,fallback);
    }
    static synchronized void remove(Context ctx,String name){
        ctx.getSharedPreferences(FILE,Context.MODE_PRIVATE).edit().remove(name).commit();
    }
    static synchronized boolean clear(Context ctx){
        try{
            boolean cleared=ctx.getSharedPreferences(FILE,Context.MODE_PRIVATE).edit().clear().commit();
            KeyStore store=KeyStore.getInstance("AndroidKeyStore");store.load(null);
            if(store.containsAlias(ALIAS))store.deleteEntry(ALIAS);
            return cleared;
        }catch(Exception e){return false;}
    }
}
