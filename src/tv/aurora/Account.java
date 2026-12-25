package tv.aurora;

import static tv.aurora.Net.*;

import android.content.SharedPreferences;
import android.security.keystore.*;
import java.security.KeyStore;
import java.util.Base64;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import org.json.*;

// Port of the device flow used by XStreaming, with local Android Keystore storage.
final class Account {
  static final String LOGIN = "https://login.microsoftonline.com/consumers/oauth2/v2.0/",
      CLIENT = "1f907974-e22b-4810-a9de-d9647380c97e",
      SCOPE = "xboxlive.signin openid profile offline_access";
  final SharedPreferences p;
  volatile String user = "", web = "", xid = "";
  volatile long valid;
  volatile int generation;

  Account(SharedPreferences p) {
    this.p = p;
  }

  boolean saved() {
    return p.contains("refresh");
  }

  synchronized void clear() {
    generation++;
    user = web = xid = "";
    valid = 0;
    p.edit().remove("refresh").remove("iv").remove("history").apply();
  }

  SecretKey key() throws Exception {
    KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
    ks.load(null);
    if (ks.containsAlias("aurora")) return (SecretKey) ks.getKey("aurora", null);
    KeyGenerator g = KeyGenerator.getInstance("AES", "AndroidKeyStore");
    g.init(
        new KeyGenParameterSpec.Builder(
                "aurora", KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes("GCM")
            .setEncryptionPaddings("NoPadding")
            .build());
    return g.generateKey();
  }

  String refresh() throws Exception {
    Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
    c.init(
        Cipher.DECRYPT_MODE,
        key(),
        new GCMParameterSpec(128, Base64.getDecoder().decode(p.getString("iv", ""))));
    return new String(c.doFinal(Base64.getDecoder().decode(p.getString("refresh", ""))), "UTF-8");
  }

  JSONObject code() throws Exception {
    return json(LOGIN + "devicecode", form("client_id", CLIENT, "scope", SCOPE));
  }

  JSONObject poll(String device) throws Exception {
    return json(
        LOGIN + "token",
        form(
            "grant_type",
            "urn:ietf:params:oauth:grant-type:device_code",
            "client_id",
            CLIENT,
            "device_code",
            device));
  }

  void renew() throws Exception {
    if (valid > System.currentTimeMillis() && !user.isEmpty()) return;
    int gen = generation;
    authorize(
        json(
            LOGIN + "token",
            form(
                "client_id",
                CLIENT,
                "scope",
                SCOPE,
                "grant_type",
                "refresh_token",
                "refresh_token",
                refresh())),
        gen);
  }

  void authorize(JSONObject token, int gen) throws Exception {
    String v =
        json(
                "https://user.auth.xboxlive.com/user/authenticate",
                obj(
                    "Properties",
                    obj(
                        "AuthMethod",
                        "RPS",
                        "RpsTicket",
                        "d=" + token.getString("access_token"),
                        "SiteName",
                        "user.auth.xboxlive.com"),
                    "RelyingParty",
                    "http://auth.xboxlive.com",
                    "TokenType",
                    "JWT"),
                "x-xbl-contract-version",
                "1")
            .getString("Token");
    JSONObject x = xsts(v, "http://xboxlive.com"),
        claim = x.getJSONObject("DisplayClaims").getJSONArray("xui").getJSONObject(0);
    synchronized (this) {
      if (gen != generation) throw new InterruptedException();
      if (token.has("refresh_token")) {
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, key());
        String secret =
            Base64.getEncoder()
                .encodeToString(c.doFinal(token.getString("refresh_token").getBytes("UTF-8")));
        p.edit()
            .putString("refresh", secret)
            .putString("iv", Base64.getEncoder().encodeToString(c.getIV()))
            .apply();
      }
      web = "XBL3.0 x=" + claim.getString("uhs") + ";" + x.getString("Token");
      xid = val(claim, "xid");
      user = v;
      valid = System.currentTimeMillis() + 2700000;
    }
  }

  JSONObject xsts(String user, String audience) throws Exception {
    return json(
        "https://xsts.auth.xboxlive.com/xsts/authorize",
        obj(
            "Properties",
            obj("SandboxId", "RETAIL", "UserTokens", new JSONArray().put(user)),
            "RelyingParty",
            audience,
            "TokenType",
            "JWT"),
        "x-xbl-contract-version",
        "1");
  }

  String transfer() throws Exception {
    return json(
            "https://login.live.com/oauth20_token.srf",
            form(
                "client_id",
                CLIENT,
                "grant_type",
                "refresh_token",
                "refresh_token",
                refresh(),
                "scope",
                "service::http://Passport.NET/purpose::PURPOSE_XBOX_CLOUD_CONSOLE_TRANSFER_TOKEN"))
        .getString("access_token");
  }

  JSONObject social(String endpoint, int version) throws Exception {
    renew();
    return json(
        "https://" + endpoint,
        null,
        "Authorization",
        web,
        "x-xbl-contract-version",
        "" + version,
        "Accept-Language",
        Languages.tags[Languages.current.id]);
  }

  JSONObject cloud() throws Exception {
    renew();
    String t = xsts(user, "http://gssv.xboxlive.com/").getString("Token");
    for (String s : new String[] {"xgpuweb", "xgpuwebf2p"}) {
      try {
        return json(
            "https://" + s + ".gssv-play-prod.xboxlive.com/v2/login/user",
            obj("token", t, "offeringId", s),
            "x-gssv-client",
            "XboxComBrowser");
      } catch (Failure e) {
        if (s.endsWith("f2p") || e.status >= 500) throw e;
      }
    }
    throw new java.io.IOException("Xbox Cloud Gaming");
  }
}
