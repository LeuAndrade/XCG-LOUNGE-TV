package tv.aurora;

import static tv.aurora.Net.*;

import java.io.*;
import java.util.*;
import org.json.*;

final class Store {
  static class Game {
    String id,
        title,
        pub = "",
        cloud = "",
        tile = "",
        hero = "",
        wide = "",
        desc = "",
        price = "",
        date = "",
        age = "",
        extras = "",
        xid = "",
        plans = "";
    List<String> genres = new ArrayList<>(), shots = new ArrayList<>();
    LinkedHashMap<String, List<Game>> channels = new LinkedHashMap<>();

    Game(String id) {
      this.id = id;
      title = id;
    }

    String pic(boolean landscape) {
      return landscape && !wide.isEmpty() ? wide : tile;
    }

    void arts(JSONArray a) {
      for (int i = 0; i < a.length(); i++) {
        JSONObject p = a.optJSONObject(i);
        if (p == null) continue;
        String u = val(p, "uri");
        switch (p.optInt("imagePurpose")) {
          case 2:
            tile = u;
            break;
          case 8:
            hero = u;
            break;
          case 10:
            wide = u;
            break;
        }
      }
    }

    static String img(JSONObject v, String k) {
      String u = val(sub(v, k), "URL");
      return u.startsWith("//") ? "https:" + u : u;
    }

    void metadata(JSONObject v) {
      shots.clear();
      title = v.optString("ProductTitle", title);
      pub = val(v, "PublisherName");
      cloud = val(v, "XCloudTitleId");
      xid = val(v, "XboxTitleId");
      desc = val(v, "ProductDescription");
      date = val(v, "OriginalReleaseDate").split("T")[0];
      age = val(sub(v, "ContentRating"), "LongName");
      tile = img(v, "Image_Tile");
      hero = img(v, "Image_Hero");
      wide = img(v, "Image_TitledHero");
      genres = strings(arr(v, "LocalizedCategories"));
      if (genres.isEmpty()) genres = strings(arr(v, "Categories"));
      JSONArray a = arr(v, "Screenshots");
      for (int i = 0; i < a.length(); i++) {
        String u = val(a.optJSONObject(i), "URL");
        if (!u.isEmpty()) shots.add(u.startsWith("//") ? "https:" + u : u);
      }
      ArrayList<String> tags = new ArrayList<>();
      a = arr(v, "Attributes");
      for (int i = 0; i < a.length(); i++) {
        String s = val(a.optJSONObject(i), "LocalizedName");
        if (!s.isEmpty()) tags.add(s);
      }
      extras = String.join("   •   ", tags);
      price = val(sub(sub(v, "AnonymousPrice"), "MSRP"), "formattedValue");
    }
  }

  static List<String> strings(JSONArray a) {
    List<String> l = new ArrayList<>();
    for (int i = 0; i < a.length(); i++) l.add(a.optString(i));
    return l;
  }

  LinkedHashMap<String, Game> games = new LinkedHashMap<>();
  LinkedHashMap<String, List<Game>> rows = new LinkedHashMap<>();

  static Store parse(JSONObject input) throws Exception {
    Store s = new Store();
    JSONObject all = input.getJSONObject("products"),
        art = sub(input, "art"),
        r = input.getJSONObject("rows");
    Iterator<String> k =
        input.has("order") ? strings(input.getJSONArray("order")).iterator() : r.keys();
    while (k.hasNext()) {
      String name = k.next();
      List<Game> list = new ArrayList<>();
      for (String id : strings(r.getJSONArray(name))) {
        Game g = s.games.get(id);
        if (g == null) {
          JSONObject v = all.optJSONObject(id);
          if (v == null || val(v, "ProductTitle").isEmpty()) continue;
          g = new Game(id);
          g.metadata(v);
          g.arts(arr(art, id));
          s.games.put(id, g);
        }
        list.add(g);
      }
      if (!list.isEmpty()) s.rows.put(name, list);
    }
    if (s.games.isEmpty()) throw new IOException("Catálogo vazio");
    return s;
  }

  static List<JSONObject> page(String html) throws Exception {
    int b = html.indexOf("id=\"__SSR_LOADER_DATA__\"");
    if (b < 0) throw new IOException("Xbox • formato alterado");
    int a = html.indexOf('>', b) + 1;
    JSONArray qs =
        new JSONObject(html.substring(a, html.indexOf("</script>", a)))
            .getJSONObject("json")
            .getJSONArray("queries");
    ArrayList<JSONObject> out = new ArrayList<>();
    for (int i = 0; i < qs.length(); i++) {
      JSONObject v = qs.getJSONObject(i).getJSONObject("state").optJSONObject("data");
      if (v != null) out.add(v);
    }
    return out;
  }

  static String base(boolean en) {
    return "https://play.xbox.com/" + Languages.locale(en).toLowerCase(Locale.ROOT);
  }

  static JSONObject products(List<String> ids, boolean en) throws Exception {
    return json(
            "https://catalog.gamepass.com/v3/products?market=BR&language="
                + Languages.locale(en)
                + "&hydration=RemoteLowJade0",
            obj("Products", new JSONArray(ids)),
            "calling-app-name",
            "Xbox Cloud Gaming Web",
            "calling-app-version",
            "24.17.63",
            "ms-cv",
            "0")
        .getJSONObject("Products");
  }

  interface Check {
    boolean active();
  }

  static JSONObject update(boolean en, Store old, Check check) throws Exception {
    JSONObject rows = obj(), art = obj(), all = obj();
    JSONArray order = new JSONArray();
    Set<String> ids = new LinkedHashSet<>();
    for (String path : new String[] {"games", "game-pass-games"}) {
      if (!check.active()) throw new InterruptedException();
      for (JSONObject v : page(http(base(false) + "/gallery/" + path, "GET", null))) {
        if (v.has("products") && v.has("title")) {
          String name =
              en
                  ? (path.equals("games") ? "Free streaming with ads" : "All games")
                  : v.getString("title");
          if (!rows.has(name)) order.put(name);
          rows.put(name, v.getJSONArray("products"));
          ids.addAll(strings(v.getJSONArray("products")));
        }
        if (v.has("keyArts"))
          art.put(v.getJSONObject("ids").getString("storeId"), v.getJSONArray("keyArts"));
      }
    }
    if (rows.length() < 2) throw new IOException("Galerias incompletas");
    for (String rail :
        new String[] {
          "e7590b22-e299-44db-ae22-25c61405454c",
          "06323672-b8c8-43cc-b0de-32d5a9834749",
          "e4c1d680-2c70-45e4-a38d-8a292c68c700",
          "31ff2361-2772-4622-849b-f4f1abb4ad1b",
          "9c86f07a-f3e8-45ad-82a0-a1f759597059"
        }) {
      if (!check.active()) throw new InterruptedException();
      try {
        JSONArray source =
            new JSONArray(
                http(
                    "https://catalog.gamepass.com/sigls/v2?id="
                        + rail
                        + "&market=BR&language="
                        + Languages.locale(en),
                    "GET",
                    null));
        String name = source.getJSONObject(0).getString("title");
        Set<String> valid = new LinkedHashSet<>();
        for (int j = 1; j < source.length(); j++) {
          String id = val(source.getJSONObject(j), "id");
          if (id.matches("[0-9A-Z]{12}")) valid.add(id);
        }
        if (!valid.isEmpty() && !rows.has(name)) {
          rows.put(name, new JSONArray(valid));
          order.put(name);
          ids.addAll(valid);
        }
      } catch (Exception ignored) {
      }
    }
    if (rows.length() <= 2 && old.rows.size() > 2)
      throw new IOException("Categorias indisponíveis");
    ArrayList<String> list = new ArrayList<>(ids);
    for (int i = 0; i < list.size(); i += 40) {
      if (!check.active()) throw new InterruptedException();
      List<String> group = list.subList(i, Math.min(i + 40, list.size()));
      JSONObject batch = products(group, en);
      for (String id : group) {
        JSONObject v = batch.optJSONObject(id);
        if (v == null || val(v, "XCloudTitleId").isEmpty()) continue;
        v.remove("XCloudOfferings");
        v.remove("Streamability");
        all.put(id, v);
      }
    }
    if (all.length() < ids.size() * .8) throw new IOException("Resposta parcial");
    return obj("order", order, "rows", rows, "art", art, "products", all);
  }

  static Game product(String id, Store store, boolean en, Check active) throws Exception {
    String url = base(false) + "/products/" + id;
    Game g = detail(id, http(url, "GET", null), store, en);
    if (g.channels.isEmpty() && active.active()) {
      String slug =
          java.text.Normalizer.normalize(g.title, java.text.Normalizer.Form.NFD)
              .toLowerCase(Locale.ROOT)
              .replaceAll("[^a-z0-9]+", "-")
              .replaceAll("^-|-$", "");
      if (!slug.isEmpty())
        try {
          Game alt = detail(id, http(url + "/" + slug, "GET", null), store, en);
          if (!alt.channels.isEmpty()) return alt;
        } catch (Exception ignored) {
        }
    }
    return g;
  }

  static Game detail(String id, String html, Store s, boolean en) throws Exception {
    Game g = new Game(id);
    JSONObject mods = obj();
    for (JSONObject v : page(html)) {
      if (id.equals(val(v, "StoreId"))) g.metadata(v);
      if (v.has("modules")) mods = v;
      if (id.equals(val(sub(v, "ids"), "storeId"))) {
        g.arts(arr(v, "keyArts"));
        String p = val(sub(sub(v, "prices"), "msrp"), "formattedValue");
        if (!p.isEmpty()) g.price = p;
      }
    }
    if (g.title.equals(id)) throw new IOException("Produto indisponível");
    JSONArray modules = arr(mods, "modules");
    Map<String, Game> related = new HashMap<>(s.games);
    for (int i = 0; i < modules.length(); i++) {
      JSONObject m = modules.getJSONObject(i), data = sub(m, "data");
      String kind = val(m, "kind");
      if (kind.equals("IncludedWithSubscriptions")) {
        JSONArray a = arr(data, "subscriptions");
        for (int j = 0; j < a.length(); j++) g.plans += "  " + val(a.getJSONObject(j), "label");
      }
      if (!kind.equals("Channel")) continue;
      List<Game> group = new ArrayList<>();
      JSONArray items = arr(data, "items");
      for (int j = 0; j < items.length(); j++) {
        JSONObject p = items.getJSONObject(j);
        String k = val(p, "productId");
        if (!k.matches("[A-Za-z0-9]{12}") || id.equals(k)) continue;
        Game x = new Game(k);
        x.title = val(p, "title");
        x.tile = val(p, "imageUrl");
        x.price = val(sub(p, "price"), "price");
        group.add(x);
        related.put(k, x);
      }
      if (!group.isEmpty()) g.channels.put(val(data, "title"), group);
    }
    List<Game> ed = new ArrayList<>();
    JSONArray a = arr(mods, "modules");
    for (int i = 0; i < a.length(); i++) {
      JSONArray items = arr(sub(a.getJSONObject(i), "data"), "editions");
      for (int j = 0; j < items.length(); j++) {
        JSONObject v = items.getJSONObject(j);
        String k = val(v, "productId");
        if (!k.matches("[A-Za-z0-9]{12}")) continue;
        Game x = new Game(k), r = k.equals(id) ? g : related.get(k);
        x.title = val(v, "productTitle");
        if (r != null) {
          x.tile = r.tile;
          x.wide = r.wide;
        }
        x.price = val(sub(v, "price"), "price");
        ed.add(x);
      }
    }
    if (ed.size() > 1) {
      LinkedHashMap<String, List<Game>> map = new LinkedHashMap<>();
      map.put(en ? Languages.local("Compare editions") : "Comparar edições", ed);
      map.putAll(g.channels);
      g.channels = map;
    }
    return g;
  }
}
