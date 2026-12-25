package tv.aurora;

import static tv.aurora.Net.*;
import static tv.aurora.SocialData.*;

import java.io.*;
import java.security.SecureRandom;
import java.util.*;
import org.json.*;

final class XboxProfile {
  static final String PHOTO_BASE =
      "https://dlassets-ssl.xboxlive.com/public/content/ppl/gamerpics/";
  static final String GALLERY = "https://emerald.xboxservices.com/xboxcomfd/profile/gamerpics";
  static final String TAGS = "accounts.xboxlive.com/users/current/profile/gamertag";

  static class Photo {
    final String small, large;

    Photo(JSONObject v) {
      small = first(v, "thumbnailUrl");
      large = first(v, "imageUrl");
    }

    boolean valid() {
      return large.startsWith(PHOTO_BASE)
          && small.startsWith(PHOTO_BASE)
          && large.endsWith(".png")
          && small.endsWith(".png");
    }
  }

  static List<Photo> photos(JSONObject data) throws Exception {
    ArrayList<Photo> list = new ArrayList<>();
    JSONArray pics = data.getJSONArray("gamerpics");
    for (int i = 0; i < pics.length(); i++) {
      Photo p = new Photo(pics.getJSONObject(i));
      if (p.valid()) list.add(p);
    }
    if (list.isEmpty()) throw new IOException("Xbox");
    return list;
  }

  static List<Photo> gallery(Main m) throws Exception {
    try {
      byte[] cv = new byte[12];
      new SecureRandom().nextBytes(cv);
      return photos(
          json(
              GALLERY,
              null,
              "X-Ms-Api-Version",
              "1.0",
              "MS-CV",
              Base64.getEncoder().encodeToString(cv) + ".0"));
    } catch (Exception e) {
      return photos(
          new JSONObject(
              new String(bytes(m.getAssets().open("gamerpics.json"), 2000000), "UTF-8")));
    }
  }

  final Account a;
  final int generation;

  XboxProfile(Account account) {
    a = account;
    generation = a.generation;
  }

  String id() throws Exception {
    if (a.generation != generation || !a.saved()) throw new InterruptedException();
    a.renew();
    if (a.generation != generation || !a.xid.matches("[0-9]+")) throw new InterruptedException();
    return a.xid;
  }

  JSONObject call(String endpoint, String method, int version, JSONObject body) throws Exception {
    id();
    String response =
        http(
            "https://" + endpoint,
            method,
            body,
            "Authorization",
            a.web,
            "x-xbl-contract-version",
            Integer.toString(version),
            "Accept-Language",
            Languages.tags[Languages.current.id]);
    return response.trim().isEmpty() ? obj() : new JSONObject(response);
  }

  String presencePath() throws Exception {
    return "userpresence.xboxlive.com/users/xuid(" + id() + ")/state";
  }

  String readPresence() throws Exception {
    return state(call(presencePath(), "GET", 3, null));
  }

  static String state(JSONObject data) {
    String state = first(data, "state");
    return state.equalsIgnoreCase("Cloaked")
        ? "Offline"
        : state.equalsIgnoreCase("Active") ? "Online" : "";
  }

  String changePresence(boolean offline) throws Exception {
    call(presencePath(), "PUT", 3, obj("state", offline ? "Cloaked" : "Active"));
    return readPresence();
  }

  void picture(Photo p) throws Exception {
    if (!p.valid()) throw new IllegalArgumentException();
    call(
        "profile.xboxlive.com/users/me/profile/settings/batch",
        "POST",
        2,
        obj(
            "settings",
            new JSONArray()
                .put(obj("userSetting", obj("id", "PublicGamerpic", "value", p.large)))));
  }

  static String code(String raw) {
    String value = raw.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
    if (!value.matches("[A-Z0-9]{25}")) return "";
    return value.replaceAll("(.{5})(?!$)", "$1-");
  }

  static boolean validTag(String tag) {
    int length = tag.codePointCount(0, tag.length());
    return length > 0
        && length <= 15
        && Character.isLetter(tag.codePointAt(0))
        && tag.matches(length > 12 ? "[A-Za-z0-9 ]+" : "[\\p{L}\\p{M}\\p{Nd} ]+")
        && !tag.contains("  ");
  }

  static class Reservation {
    String modern, classic, suffix, unique, owner;
    boolean free;

    Reservation(JSONObject data, String id) {
      modern = first(data, "modernGamertag");
      classic = first(data, "gamertag");
      suffix = first(data, "modernGamertagSuffix");
      unique = first(data, "uniqueModernGamertag");
      if (unique.isEmpty()) unique = modern + (suffix.isEmpty() ? "" : "#" + suffix);
      owner = id;
    }

    JSONObject payload(boolean preview) {
      return obj(
          "gamertag",
          obj("gamertag", modern, "gamertagSuffix", suffix, "classicGamertag", classic),
          "reservationId",
          Long.parseLong(owner),
          "preview",
          preview,
          "useLegacyEntitlement",
          false);
    }
  }

  Reservation reserve(String name) throws Exception {
    if (!validTag(name)) throw new IllegalArgumentException();
    boolean classic = name.codePointCount(0, name.length()) > 12;
    JSONObject data =
        call(
            "gamertag.xboxlive.com/gamertags/reserve",
            "POST",
            2,
            obj(
                "reservationId",
                id(),
                classic ? "gamertag" : "modernGamertag",
                name,
                "targetGamertagFields",
                classic ? "gamertag" : "modernGamertag"));
    Reservation r = new Reservation(data, id());
    if (!data.optBoolean("promptForClassicGamertag") && !r.modern.isEmpty() && !r.classic.isEmpty())
      r.free = call(TAGS, "POST", 6, r.payload(true)).optBoolean("hasFree", false);
    return r;
  }

  void apply(Reservation r) throws Exception {
    if (!r.free
        || !id().equals(r.owner)
        || !call(TAGS, "POST", 6, r.payload(true)).optBoolean("hasFree", false))
      throw new IOException("Xbox");
    call(TAGS, "POST", 6, r.payload(false));
  }
}
