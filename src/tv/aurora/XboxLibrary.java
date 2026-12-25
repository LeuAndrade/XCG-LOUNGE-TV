package tv.aurora;

import static tv.aurora.Net.*;
import static tv.aurora.Store.*;

import java.io.*;
import java.security.*;
import java.security.spec.ECGenParameterSpec;
import java.time.*;
import java.util.*;
import org.json.*;

/**
 * Only verified direct, active licenses count as owned. Never infer ownership from play history.
 */
final class XboxLibrary {
  enum Access {
    UNKNOWN,
    OWNED,
    INCLUDED,
    TRIAL,
    FREE,
    BUY
  }

  final LinkedHashSet<String> recent = new LinkedHashSet<>(),
      owned = new LinkedHashSet<>(),
      covered = new LinkedHashSet<>(),
      trials = new LinkedHashSet<>(),
      playable = new LinkedHashSet<>(),
      locked = new LinkedHashSet<>(),
      free = new LinkedHashSet<>();
  final LinkedHashMap<String, Game> extra = new LinkedHashMap<>();
  final Set<String> verified = new HashSet<>();
  Regions offered;
  boolean recentOK, licensesOK, titlesOK;

  void merge(String id, XboxLibrary one) {
    if (one.licensesOK) verified.add(id);
    if (one.owned.contains(id)) owned.add(id);
    if (one.covered.contains(id)) covered.add(id);
    if (one.trials.contains(id)) trials.add(id);
    if (one.free.contains(id)) free.add(id);
    if (one.playable.contains(id)) {
      playable.add(id);
      locked.remove(id);
    }
    if (one.locked.contains(id)) {
      locked.add(id);
      playable.remove(id);
    }
    if (one.titlesOK) titlesOK = true;
  }

  String historyError = "", licenseError = "";

  static String id(JSONObject o) {
    String k = val(o, "productId").toUpperCase(Locale.ROOT);
    return k.matches("[0-9A-Z]{12}") ? k : "";
  }

  void rights(JSONObject response) throws Exception {
    JSONArray items = response.getJSONArray("items");
    for (int i = 0; i < items.length(); i++) {
      JSONObject x = items.getJSONObject(i);
      String k = id(x);
      if (k.isEmpty() || !"Active".equalsIgnoreCase(val(x, "status"))) continue;
      String end = val(x, "endDate");
      if (!end.isEmpty())
        try {
          if (!OffsetDateTime.parse(end).toInstant().isAfter(Instant.now())) continue;
        } catch (Exception ignored) {
          continue;
        }
      String type = val(x, "productKind");
      if (!type.isEmpty()
          && !type.equalsIgnoreCase("Game")
          && !type.equalsIgnoreCase("Durable")
          && !type.equalsIgnoreCase("Application")
          && !type.equalsIgnoreCase("GameBundle")) continue;
      JSONObject trial = sub(x, "trialData");
      if (trial.optBoolean("isTrial") || trial.optBoolean("isInTrialPeriod")) trials.add(k);
      else if ("Single".equalsIgnoreCase(val(x, "acquisitionType"))
          && arr(x, "satisfiedByProductIds").length() == 0) owned.add(k);
      else covered.add(k);
    }
  }

  void titles(JSONObject response, boolean mru) throws Exception {
    JSONArray list = response.getJSONArray("results");
    for (int i = 0; i < list.length(); i++) {
      JSONObject item = list.getJSONObject(i), d = sub(item, "details");
      String k = id(d);
      if (k.isEmpty()) k = id(item);
      if (k.isEmpty()) continue;
      if (mru) recent.add(k);
      if (mru) continue;
      if (d.optBoolean("isFreeInStore")) free.add(k);
      if (d.optBoolean("hasEntitlement")) playable.add(k);
      if (!mru
          && Boolean.FALSE.equals(d.opt("hasEntitlement"))
          && Boolean.FALSE.equals(d.opt("isFreeInStore"))
          && arr(d, "userSubscriptions").length() == 0) locked.add(k);
    }
    if (mru) recentOK = true;
    else titlesOK = true;
  }

  Access state(Game g) {
    String k = g.id;
    if (owned.contains(k)) return Access.OWNED;
    if (free.contains(k)
        || g.price.equalsIgnoreCase("Gratuito")
        || g.price.equalsIgnoreCase("Free")
        || g.price.equals("R$ 0,00")) return Access.FREE;
    if (covered.contains(k)) return Access.INCLUDED;
    if (trials.contains(k)) return Access.TRIAL;
    if (playable.contains(k)) return Access.INCLUDED;
    if ((licensesOK || verified.contains(k))
        && titlesOK
        && locked.contains(k)
        && !g.price.isEmpty()) return Access.BUY;
    return Access.UNKNOWN;
  }

  List<Game> games(Collection<String> ids, Store store) {
    List<Game> out = new ArrayList<>();
    for (String k : ids) {
      Game g = store.games.get(k);
      if (g == null) g = extra.get(k);
      if (g != null) out.add(g);
    }
    return out;
  }

  void hydrate(Store store, Store.Check check, boolean en) {
    Set<String> missing = new LinkedHashSet<>(recent);
    missing.addAll(owned);
    missing.removeAll(store.games.keySet());
    ArrayList<String> ids = new ArrayList<>(missing);
    for (int i = 0; i < ids.size() && check.active(); i += 40)
      try {
        List<String> group = ids.subList(i, Math.min(i + 40, ids.size()));
        JSONObject batch = Store.products(group, en);
        for (String k : group) {
          JSONObject v = batch.optJSONObject(k);
          if (v == null || val(v, "ProductTitle").isEmpty()) continue;
          Game g = new Game(k);
          g.metadata(v);
          extra.put(k, g);
        }
      } catch (Exception ignored) {
      }
  }

  static final String PATH = "/v8.0/collections/b2bLicensePreview";

  // Xbox's signed HTTP envelope. Use the platform provider for P-256 signatures.
  static String sign(PrivateKey key, String auth, JSONObject body) throws Exception {
    long timestamp = (System.currentTimeMillis() / 1000 + 11644473600L) * 10000000L;
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    DataOutputStream out = new DataOutputStream(bytes);
    out.writeInt(1);
    out.writeByte(0);
    out.writeLong(timestamp);
    out.writeByte(0);
    for (String s : new String[] {"POST", PATH, auth, body.toString()}) {
      out.write(s.getBytes("UTF-8"));
      out.writeByte(0);
    }
    Signature signer = Signature.getInstance("SHA256withECDSA");
    signer.initSign(key);
    signer.update(bytes.toByteArray());
    byte[] der = signer.sign(), raw = new byte[64];
    int pos = 2;
    for (int part = 0; part < 2; part++) {
      if (der[pos++] != 2) throw new SignatureException();
      int n = der[pos++] & 255;
      if (n < 1 || n > 33 || pos + n > der.length) throw new SignatureException();
      int len = Math.min(n, 32);
      System.arraycopy(der, pos + n - len, raw, (part + 1) * 32 - len, len);
      pos += n;
    }
    bytes.reset();
    out.writeInt(1);
    out.writeLong(timestamp);
    out.write(raw);
    return Base64.getEncoder().encodeToString(bytes.toByteArray());
  }

  void purchases(Account account, Store.Check check) throws Exception {
    purchases(account, check, null);
  }

  void purchases(Account account, Store.Check check, String id) throws Exception {
    account.renew();
    JSONObject token = account.xsts(account.user, "http://licensing.xboxlive.com");
    String auth =
        "XBL3.0 x="
            + token
                .getJSONObject("DisplayClaims")
                .getJSONArray("xui")
                .getJSONObject(0)
                .getString("uhs")
            + ";"
            + token.getString("Token");
    KeyPairGenerator keys = KeyPairGenerator.getInstance("EC");
    keys.initialize(new ECGenParameterSpec("secp256r1"));
    PrivateKey key = keys.generateKeyPair().getPrivate();
    Set<String> visited = new HashSet<>();
    String next = "";
    do {
      if (!check.active() || !visited.add(next) || visited.size() > 100) return;
      JSONObject body =
          obj(
              "maxPageSize",
              100,
              "excludeDuplicates",
              true,
              "expandSatisfyingItems",
              true,
              "market",
              "neutral",
              "entitlementFilters",
              new JSONArray().put("*:Game"));
      if (id != null) body.put("productSkuIds", new JSONArray().put(obj("productId", id)));
      if (!next.isEmpty()) body.put("continuationToken", next);
      JSONObject page =
          json(
              "https://collections.mp.microsoft.com" + PATH,
              body,
              "Authorization",
              auth,
              "Signature",
              sign(key, auth, body));
      rights(page);
      next = val(page, "continuationToken");
    } while (!next.isEmpty());
    licensesOK = true;
  }

  void cloudData(Account account, Store.Check check) throws Exception {
    cloudData(account, check, null);
  }

  void cloudData(Account account, Store.Check check, String id) throws Exception {
    JSONObject login = account.cloud();
    offered = new Regions(login);
    String root = offered.find("").base;
    String bearer = "Bearer " + login.getString("gsToken");
    if (id != null) {
      if (check.active())
        titles(
            json(
                root + "/v2/titles",
                obj("alternateIdType", "productId", "alternateIds", new JSONArray().put(id)),
                "Authorization",
                bearer,
                "x-gssv-client",
                "XboxComBrowser"),
            false);
      return;
    }
    for (boolean mru : new boolean[] {true, false}) {
      if (!check.active()) return;
      try {
        titles(
            json(
                root + "/v2/titles" + (mru ? "/mru?mr=25" : ""),
                null,
                "Authorization",
                bearer,
                "x-gssv-client",
                "XboxComBrowser"),
            mru);
      } catch (Exception e) {
        if (mru) historyError = Net.error(e);
      }
    }
  }
}
