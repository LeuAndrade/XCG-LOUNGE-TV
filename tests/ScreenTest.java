package tv.aurora;

import static org.junit.Assert.*;

import android.graphics.*;
import java.io.*;
import java.nio.file.*;
import org.json.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "pt-rBR", manifest = Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ScreenTest {
  static String get(String name) throws Exception {
    return new String(Files.readAllBytes(Paths.get(name)), "UTF-8");
  }

  void shot(Board b, String name) throws Exception {
    b.layout(0, 0, 1280, 720);
    Bitmap bitmap = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888);
    Canvas canvas = new Canvas(bitmap);
    if (b.page == Board.GUIDE || (b.page == Board.SOCIAL && b.m.stream != null)) {
      b.c = canvas;
      b.pic(b.detail.hero, 0, 0, 1280, 720, 0, 1280);
    }
    b.draw(canvas);
    if (b.page == Board.HOME && b.row >= 3 && b.col == 0)
      assertEquals("Fileira " + b.row, Board.GREEN, bitmap.getPixel(104, 500));
    if (b.page == Board.DETAIL && b.row >= 2 && b.col == 0)
      assertEquals("Galeria " + b.row, Board.GREEN, bitmap.getPixel(104, 470));
    try (OutputStream out = new FileOutputStream("../screens/" + name + ".png")) {
      bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
    }
  }

  @Test
  public void draw() throws Exception {
    Main m = Robolectric.buildActivity(Main.class).create().get();
    Board b = m.b;
    b.animate = false;
    m.store = Store.parse(new JSONObject(get("../../assets/seed.json")));
    m.buildFeed();
    assertTrue(m.store.games.size() > 660);
    JSONArray pics = new JSONArray(get("../pics/list.json"));
    for (int i = pics.length() - 1; i >= 0; i--) {
      if (pics.getJSONArray(i).getInt(1) == 1280 && i > 3) continue;
      Bitmap bmp = BitmapFactory.decodeFile("../pics/" + i + ".jpg");
      JSONArray e = pics.getJSONArray(i);
      if (bmp != null) b.art.cache.put(Art.url(e.getString(0), e.getInt(1)), bmp);
    }
    b.mini.pool.shutdownNow();
    b.art.pool.shutdownNow();
    b.status = "";
    b.note = "";
    shot(b, "Entrar");
    m.key(1, 0, false);
    m.key(0, 0, true);
    assertEquals(Board.HOME, b.page);
    shot(b, "Inicio");
    m.key(-1, 0, false);
    assertEquals(0, b.rail);
    m.key(0, 1, false);
    assertEquals(Board.FAV, b.rail);
    shot(b, "Lateral");
    m.key(0, -1, false);
    assertEquals(Board.HOME, b.rail);
    m.back();
    m.key(0, -1, false);
    m.key(1, 0, false);
    m.key(0, 0, true);
    assertEquals(Board.GRID, b.page);
    m.browse(Board.HOME);
    m.key(0, 1, false);
    m.key(1, 0, false);
    assertEquals(1, b.col);
    shot(b, "Fila");
    m.key(0, 1, false);
    shot(b, "Linha2");
    m.key(0, 1, false);
    assertEquals(3, b.row);
    assertEquals(
        "Mais populares na nuvem", new java.util.ArrayList<>(b.feed.keySet()).get(b.row - 1));
    b.col = 0;
    shot(b, "Novidades");
    int count = b.feed.size();
    for (int r = 4; r <= count; r++) {
      m.key(0, 1, false);
      assertEquals(r, b.row);
    }
    shot(b, "Ultima");
    m.browse(Board.FAV);
    m.shelf = 0;
    m.library.recent.add("BT5P2X999VH2");
    m.filter();
    assertEquals("BT5P2X999VH2", b.filtered.get(0).id);
    m.shelf = 1;
    m.filter();
    assertTrue(b.filtered.isEmpty());
    m.library.owned.add("BT5P2X999VH2");
    m.filter();
    assertEquals(1, b.filtered.size());
    m.library = new XboxLibrary();
    m.browse(Board.GRID);
    m.changePage(1);
    assertEquals(20, b.offset);
    m.changePage(-1);
    shot(b, "Catalogo");
    b.search = "fortnite";
    m.filter();
    assertTrue(b.filtered.size() > 0);
    m.browse(Board.HOME);
    Store.Game g = Store.detail("BT5P2X999VH2", get("../detail"), m.store, false);
    System.out.println("channels " + g.channels.keySet() + " shots " + g.shots.size());
    assertTrue(g.channels.size() >= 4);
    assertTrue(g.shots.size() > 0);
    b.go(Board.DETAIL);
    m.bind(g);
    shot(b, "Detalhes");
    m.key(0, 1, false);
    m.key(0, 0, true);
    assertEquals(Board.PHOTO, b.page);
    m.back();
    assertEquals(Board.DETAIL, b.page);
    m.key(0, 1, false);
    m.key(0, 1, false);
    assertEquals(3, b.row);
    shot(b, "Extras");
    m.settings();
    shot(b, "Ajustes");
    m.key(0, 1, false);
    m.key(1, 0, false);
    assertEquals("FastDecoder", m.decoder());
    m.key(1, 0, false);
    assertEquals("SurfaceDecoder", m.decoder());
    m.key(-1, 0, false);
    m.key(0, 1, false);
    m.key(1, 0, false);
    assertEquals(1, m.hub.group);
    shot(b, "Rede");
    m.pref.edit().putString("refresh", "").apply(); // saved state only, offline fixture
    m.hub.regions = serverList();
    m.key(0, 0, true);
    assertTrue(m.hub.picking);
    m.key(0, 1, false);
    m.key(0, 0, true);
    assertEquals("one", m.hub.selected());
    assertEquals("https://one.xboxlive.com", m.hub.regions.resolve(m.hub.selected(), false).base);
    m.key(0, 0, true);
    assertTrue(m.hub.picking);
    m.key(0, 1, false);
    m.back();
    assertEquals("one", m.hub.selected());
    m.key(0, 0, true);
    assertTrue(m.hub.picking);
    m.key(0, -1, false);
    m.key(0, -1, false);
    m.key(0, 0, true);
    assertEquals("", m.hub.selected());
    m.pref.edit().remove("refresh").apply();
    m.hub.regions = null;
    m.hub.regionNote = "";
    m.key(-1, 0, false);
    m.key(0, 1, false);
    m.key(0, 1, false);
    m.key(1, 0, false);
    assertEquals(3, m.hub.group);
    m.key(0, 1, false);
    m.key(0, 0, true);
    assertFalse(b.animate);
    m.back();
    m.social(0);
    if (Files.isReadable(Paths.get("../preview.json"))) {
      JSONObject preview = new JSONObject(get("../preview.json"));
      m.hub.player.parse(preview);
      b.note = "";
      for (int i = 0; i < preview.getJSONArray("recent").length(); i++)
        m.library.recent.add(preview.getJSONArray("recent").getString(i));
      m.hub.player.history(preview, m.store);
    }
    shot(b, "Perfil");
    if (!m.hub.player.titles.isEmpty()) {
      m.key(0, 1, false);
      m.key(0, 1, false);
      assertEquals(2, m.hub.profileRow);
      shot(b, "Conquistas");
    }
    m.back();
    assertArrayEquals(
        new int[] {17, 45},
        Session.queue(
            new JSONObject(
                "{\"waitingDetails\":{\"positionInQueue\":17,\"estimatedWaitInSeconds\":45}}")));
    assertArrayEquals(new int[] {-1, -1}, Session.queue(new JSONObject()));
    assertTrue(
        Session.limit("m=video 9 RTP/AVP 96\r\nc=IN IP4 0.0.0.0\r\n", 20, 30)
            .contains("b=AS:20000\r\na=framerate:30"));
    b.detail = g;
    m.stream = new Stream(m, m, m.account, g.cloud, 1080, 0, 60, false, false, 0);
    m.started = true;
    b.go(Board.PLAY);
    m.back();
    assertEquals(Board.GUIDE, b.page);
    for (String u : new String[] {g.tile, g.hero}) {
      Bitmap pic = b.art.cache.get(Art.url(u, u.equals(g.tile) ? 320 : 1280));
      if (pic != null)
        b.mini.cache.put(
            Art.url(u, 160),
            Bitmap.createScaledBitmap(pic, 160, 160 * pic.getHeight() / pic.getWidth(), true));
    }
    shot(b, "Guia");
    m.key(-1, 0, false);
    assertEquals(Board.SOCIAL, b.page);
    assertEquals(0, m.socialMode);
    shot(b, "PerfilGuia");
    m.back();
    assertEquals(Board.GUIDE, b.page);
    b.choice = 9;
    m.key(0, 0, true);
    assertEquals(Board.SET, b.page);
    m.back();
    assertEquals(Board.GUIDE, b.page);
    m.key(0, -1, false);
    assertTrue(m.hub.tabs);
    m.key(0, 1, false);
    assertFalse(m.hub.tabs);
    m.key(0, 1, false);
    m.key(0, 1, false);
    m.key(0, 0, true);
    assertTrue(m.stream.statsOn);
    m.back();
    assertEquals(Board.PLAY, b.page);
    m.stream.stop();
    m.stream = null;
    m.io.shutdownNow();
  }

  static Regions serverList() throws Exception {
    return new Regions(
        Net.obj(
            "offeringSettings",
            Net.obj(
                "regions",
                new JSONArray()
                    .put(Net.obj("name", "One", "baseUri", "https://one.xboxlive.com/"))
                    .put(
                        Net.obj(
                            "name",
                            "Two",
                            "baseUri",
                            "https://two.xboxlive.com",
                            "isDefault",
                            true))
                    .put(Net.obj("name", "One", "baseUri", "https://bad.example"))
                    .put(Net.obj("name", "Invalid", "baseUri", "http://invalid.xboxlive.com")))));
  }

  @Test
  public void routing() throws Exception {
    Regions r = serverList();
    assertEquals(2, r.all.size());
    assertEquals("two", r.resolve("", false).id);
    assertEquals("one", r.resolve("one", true).id);
    try {
      r.resolve("offline", false);
      fail("Expected unavailable region");
    } catch (IOException expected) {
      assertTrue(expected.getMessage().contains("Automático"));
    }
  }

  @Test
  public void progress() throws Exception {
    PlayerCard p = new PlayerCard();
    p.history(
        Net.obj(
            "titles",
            new JSONArray()
                .put(
                    Net.obj(
                        "titleId",
                        "123",
                        "name",
                        "Test",
                        "achievement",
                        Net.obj(
                            "currentAchievements",
                            3,
                            "totalAchievements",
                            4,
                            "currentGamerscore",
                            40)))),
        new Store());
    assertEquals(75, p.titles.get(0).percent);
    assertEquals("3 / 4", p.titles.get(0).counts());
  }

  @Test
  public void communityViews() throws Exception {
    Main m = Robolectric.buildActivity(Main.class).create().get();
    Board b = m.b;
    b.animate = false;
    b.mini.pool.shutdownNow();
    b.art.pool.shutdownNow();
    m.store = Store.parse(new JSONObject(get("../../assets/seed.json")));
    m.buildFeed();
    Store.Game game = m.store.games.get("9N8PMW7QMD3D"), other = m.store.games.get("BT5P2X999VH2");
    assertNotNull(game);
    assertNotNull(other);
    JSONArray assets = new JSONArray(get("../pics/list.json"));
    for (int k = 0; k < assets.length(); k++) {
      String u = assets.getJSONArray(k).getString(0);
      if (u.equals(game.hero) || u.equals(other.hero)) cache(b, u, 1280, k + ".jpg");
      if (u.equals(game.tile) || u.equals(other.tile)) cache(b, u, 160, k + ".jpg");
    }
    m.hub.player.tag = "TV";
    PlayerCard fresh = new PlayerCard();
    fresh.tag = "TV";
    fresh.image = "https://example.invalid/me";
    PlayerCard original = m.hub.player;
    m.hub.acceptCard(fresh, false);
    assertSame(original, m.hub.player);
    assertEquals(fresh.image, m.hub.player.image);
    cache(b, fresh.image, 160, "user8.png");
    m.browse(Board.HOME);
    b.rail = 2;
    m.key(0, 1, false);
    assertEquals(6, b.rail);
    shot(b, "Lateral");
    m.key(0, 1, false);
    assertEquals(4, b.rail);
    m.key(0, -1, false);
    assertEquals(6, b.rail);
    m.key(0, 0, true);
    assertEquals(Board.LOGIN, b.page);
    assertEquals(1, m.pendingSocial);
    m.browse(Board.HOME);
    m.social(1);
    assertEquals(1, m.socialMode);
    Community list = m.community;
    list.error = "";
    for (int i = 1; i < 7; i++) {
      SocialData.Person person =
          new SocialData.Person(
              Net.obj(
                  "xuid",
                  "10" + i,
                  "isFriend",
                  true,
                  "gamertag",
                  "Perfil " + i,
                  "displayPicRaw",
                  "https://example.invalid/" + i,
                  "presenceState",
                  i < 3 ? "Online" : "Offline",
                  "presenceText",
                  i == 1 ? game.title : "",
                  "gamerScore",
                  "235"));
      person.seen = System.currentTimeMillis() - i * 3600000L;
      cache(b, person.photo, 160, "avatar" + i + ".png");
      list.rows.add(new SocialData.Row(person));
    }
    SocialData.Row r = list.rows.get(0);
    JSONObject msg =
        Net.obj(
            "sender",
            "101",
            "contentPayload",
            Net.obj(
                "content",
                Net.obj(
                    "parts", new JSONArray().put(Net.obj("contentType", "text", "text", "Oi!")))));
    JSONObject convo =
        Net.obj(
            "participants",
            new JSONArray().put("102").put("101"),
            "isRead",
            false,
            "lastMessage",
            msg);
    JSONArray entries =
        new JSONArray()
            .put(convo)
            .put(Net.obj("participants", new JSONArray().put("102").put("103").put("104")));
    java.util.List<SocialData.Row> parsed =
        list.service.parseInbox(
            Net.obj("primary", Net.obj("conversations", entries)),
            java.util.Collections.singletonMap("101", r.person),
            "102");
    assertEquals(r.person, parsed.get(0).person);
    assertEquals("Oi!", parsed.get(0).preview);
    assertTrue(parsed.get(0).unread);
    assertFalse(parsed.get(1).unread);
    assertEquals("", parsed.get(1).person.id);
    list.rows.add(0, parsed.get(0));
    list.unread = 1;
    list.badge = 1;
    m.key(0, 1, false);
    assertTrue(list.friendTabs);
    m.key(0, 1, false);
    m.key(0, 0, true);
    assertEquals(4, m.socialMode);
    m.back();
    assertEquals(list, m.community);
    m.key(0, 1, false);
    shot(b, "Amigos");
    m.key(0, 0, true);
    assertEquals(6, m.socialMode);
    Community profile = m.community;
    profile.error = "";
    profile.card.history(
        Net.obj(
            "titles",
            new JSONArray()
                .put(
                    Net.obj(
                        "name",
                        game.title,
                        "titleId",
                        game.xid,
                        "achievement",
                        Net.obj(
                            "currentAchievements",
                            2,
                            "totalAchievements",
                            62,
                            "currentGamerscore",
                            45,
                            "totalGamerscore",
                            1330)))),
        m.store);
    shot(b, "Amigo");
    m.key(0, 0, true);
    assertEquals(4, m.socialMode);
    assertEquals("101", m.community.target.person.id);
    m.community.error = "";
    m.key(0, 1, false);
    assertEquals(2, m.community.index);
    shot(b, "Conversa");
    m.community.chat.add(new SocialData.Bubble("Oi!", "101", "102", System.currentTimeMillis()));
    m.community.chat.add(
        new SocialData.Bubble("Vamos jogar?", "102", "102", System.currentTimeMillis()));
    shot(b, "Mensagens");
    m.back();
    assertEquals(profile, m.community);
    m.key(0, 1, false);
    m.key(0, 0, true);
    assertEquals(2, m.socialMode);
    assertEquals("101", m.community.awards.owner);
    assertEquals(game.xid, m.community.awards.titleId);
    m.back();
    m.back();
    m.back();
    assertEquals(Board.HOME, b.page);
    m.social(3);
    assertEquals(3, m.socialMode);
    m.community.rows.add(parsed.get(0));
    m.community.error = "";
    shot(b, "Chats");
    m.back();
    m.social(0);
    m.hub.player.titles.addAll(profile.card.titles);
    m.hub.profileRow = 2;
    m.key(0, 0, true);
    assertTrue(m.community.full());
    assertEquals("", m.community.awards.owner);
    sample(m.community, true);
    shot(b, "PerfilConquistas");
    m.back();
    assertEquals(0, m.socialMode);
    assertEquals(2, m.hub.profileRow);
    b.detail = other;
    m.stream = new Stream(m, m, m.account, other.cloud, 1080, 0, 60, false, false, 0);
    m.started = true;
    m.guide();
    b.choice = 7;
    m.key(0, 0, true);
    assertEquals(2, m.socialMode);
    assertFalse(m.community.full());
    assertEquals(other.xid, m.community.awards.titleId);
    sample(m.community, false);
    shot(b, "GuiaConquistas");
    m.back();
    assertEquals(Board.GUIDE, b.page);
    m.back();
    assertEquals(Board.PLAY, b.page);
    m.stream.stop();
    m.stream = null;
    m.io.shutdownNow();
  }

  void cache(Board b, String u, int size, String filename) {
    Bitmap bmp = BitmapFactory.decodeFile("../pics/" + filename);
    if (bmp != null)
      (size == 160 ? b.mini : b.art)
          .cache.put(
              Art.url(u, size), size == 160 ? Bitmap.createScaledBitmap(bmp, 160, 160, true) : bmp);
  }

  void sample(Community s, boolean wide) {
    s.error = "";
    String[] names =
        wide
            ? new String[] {
              "Punição da Lua",
              "Matança!",
              "Estrela Ascendente",
              "Insaciável!",
              "Juntem-se!",
              "Joinha"
            }
            : new String[] {
              "Armeiro",
              "Acabe com aquelas carcaças",
              "Algum tipo de foguete",
              "Abrigo da Tempestade",
              "Liderança do Construtor",
              "Antes e Depois da Ciência"
            };
    String[] descriptions = {
      "Acerte quatro inimigos com uma única habilidade.",
      "Realize uma sequência de 3 nocautes.",
      "Chegue ao nível 20.",
      "Vença 100 partidas.",
      "Forme uma equipe com um amigo.",
      "Curta um jogador."
    };
    int[] scores = {30, 15, 100, 30, 15, 15};
    for (int i = 0; i < names.length; i++) {
      boolean earned = wide && i < 2;
      s.awards.all.add(
          new SocialData.Medal(
              Net.obj(
                  "name",
                  names[i],
                  "description",
                  wide ? descriptions[i] : "",
                  "progressState",
                  earned ? "Achieved" : "InProgress",
                  "progression",
                  Net.obj("percentage", wide && i == 2 ? 25 : wide && i == 3 ? 4 : 0),
                  "rewards",
                  new JSONArray()
                      .put(Net.obj("type", "Gamerscore", "value", wide ? scores[i] : 10)),
                  "rarity",
                  Net.obj("currentCategory", wide ? "Common" : "Rare")),
              false));
    }
    s.awards.complete = true;
    s.awards.apply();
  }

  Main local() throws Exception {
    Main m = Robolectric.buildActivity(Main.class).create().get();
    Board b = m.b;
    b.animate = false;
    b.mini.pool.shutdownNow();
    b.art.pool.shutdownNow();
    m.store = Store.parse(new JSONObject(get("../../assets/seed.json")));
    m.buildFeed();
    JSONArray pics = new JSONArray(get("../pics/list.json"));
    for (int i = pics.length() - 1; i >= 0; i--) {
      JSONArray a = pics.getJSONArray(i);
      int size = a.getInt(1);
      if (size == 1280 && i > 3) continue;
      cache(b, a.getString(0), size, i + ".jpg");
    }
    m.browse(Board.HOME);
    b.status = b.note = "";
    return m;
  }

  @Test
  public void loungePanel() throws Exception {
    Main m = local();
    Board b = m.b;
    Lounge l = m.lounge;
    l.gallery = XboxProfile.photos(new JSONObject(get("../../assets/gamerpics.json")));
    assertTrue(l.gallery.size() > 500);
    for (int i = 0; i < 28; i++) cache(b, l.gallery.get(i).small, 160, "avatar" + i + ".png");
    m.hub.player.image = l.gallery.get(7).small;
    m.hub.player.tag = "Perfil TV";
    m.hub.player.score = "2015";
    l.status = "Online";
    assertArrayEquals(new int[] {0, 2, 6, 4, 5}, Board.RAIL);
    b.row = -1;
    b.tab = 3;
    m.key(1, 0, false);
    assertEquals(5, b.tab);
    m.key(-1, 0, false);
    assertEquals(3, b.tab);
    m.key(1, 0, false);
    l.popup();
    m.pref.edit().putString("refresh", "").apply();
    shot(b, "Painel");
    m.key(0, 1, false);
    m.key(0, 0, true);
    assertEquals(Lounge.STATE, l.screen);
    m.back();
    assertEquals(Lounge.MENU, l.screen);
    for (int i = 0; i < 4; i++) m.key(0, 1, false);
    m.key(0, 0, true);
    assertEquals(2, m.hub.group);
    assertEquals(11, b.lines.size());
    shot(b, "Conta");
    m.pref.edit().remove("refresh").apply();
    l.account(3);
    shot(b, "Avatares");
    m.key(0, 1, false);
    assertEquals(7, l.index);
    m.back();
    l.account(2);
    shot(b, "Resgate");
    m.back();
    l.account(4);
    shot(b, "Gamertag");
    m.back();
    l.account(5);
    shot(b, "Privacidade");
    m.back();
    m.social(0);
    m.key(0, 0, true);
    assertEquals(Lounge.STATE, l.screen);
    shot(b, "Status");
    m.back();
    assertFalse(l.open());
    m.io.shutdownNow();
  }

  @Test
  public void verticalPaging() throws Exception {
    Main m = local();
    Board b = m.b;
    m.browse(Board.GRID);
    java.util.List<Store.Game> games = new java.util.ArrayList<>(b.filtered);
    games.sort(java.util.Comparator.comparing(g -> b.art.cache.get(Art.url(g.tile, 320)) == null));
    games = new java.util.ArrayList<>(games.subList(0, 23));
    for (int page : new int[] {Board.GRID, Board.FAV}) {
      m.browse(page);
      b.filtered.clear();
      b.filtered.addAll(games);
      if (page == Board.FAV) m.key(0, 1, false);
      assertEquals(1, b.row);
      assertEquals(0, b.gridFirst());
      for (int i = 0; i < 3; i++) m.key(0, 1, false);
      assertEquals(4, b.row);
      assertEquals(2, b.gridFirst());
      m.key(0, -1, false);
      assertEquals(1, b.gridFirst());
      m.key(0, 1, false);
      m.key(0, 1, false);
      assertEquals(5, b.row);
      if (page == Board.GRID) shot(b, "Pagina");
      m.key(0, 0, true);
      assertEquals(20, b.offset);
      assertEquals(1, b.row);
      assertEquals(0, b.col);
      for (int i = 0; i < 4; i++) m.key(1, 0, false);
      assertEquals(2, b.col);
      m.key(0, 1, false);
      assertEquals(0, b.col);
      m.key(0, 0, true);
      assertEquals(0, b.offset);
      b.filtered.subList(20, 23).clear();
      assertFalse(b.hasPages());
    }
    m.io.shutdownNow();
  }

  @Test
  public void profileData() throws Exception {
    assertEquals(
        "ABCDE-FGHIJ-KLMNO-PQRST-UVWXY", XboxProfile.code("abcde fghij-klmno-pqrst-uvwxy"));
    assertEquals("", XboxProfile.code("invalido"));
    assertTrue(XboxProfile.validTag("Perfil TV"));
    assertFalse(XboxProfile.validTag("8abc"));
    assertFalse(XboxProfile.validTag("Abcdefghijklmnop"));
    assertEquals("Offline", XboxProfile.state(new JSONObject().put("state", "Cloaked")));
    assertEquals("Online", XboxProfile.state(new JSONObject().put("state", "Active")));
    assertEquals("", XboxProfile.state(new JSONObject()));
    XboxProfile.Reservation r =
        new XboxProfile.Reservation(
            new JSONObject().put("modernGamertag", "Nome").put("modernGamertagSuffix", "99"),
            "1000");
    assertEquals("Nome#99", r.unique);
    assertTrue(r.payload(true).getBoolean("preview"));
  }

  @Test
  public void redemptionOnPhone() throws Exception {
    Main m = Robolectric.buildActivity(Main.class).create().get();
    Lounge l = m.lounge;
    l.account(2);
    l.entry = "ABCDE-FGHIJ-KLMNO-PQRST-UVWXY";
    m.key(0, 1, false);
    m.key(0, 0, true);
    assertEquals(Lounge.LINK, l.screen);
    assertNotNull(l.qr);
    int[] px = new int[300 * 300];
    l.qr.getPixels(px, 0, 300, 0, 0, 300, 300);
    com.google.zxing.BinaryBitmap source =
        new com.google.zxing.BinaryBitmap(
            new com.google.zxing.common.HybridBinarizer(
                new com.google.zxing.RGBLuminanceSource(300, 300, px)));
    assertEquals(
        "https://redeem.microsoft.com/",
        new com.google.zxing.qrcode.QRCodeReader().decode(source).getText());
    m.back();
    assertEquals(Lounge.CODE, l.screen);
    m.back();
    assertFalse(l.open());
    assertTrue(l.entry.isEmpty());
    m.io.shutdownNow();
  }

  @Test
  public void friendRoutes() throws Exception {
    SocialData.Person p = new SocialData.Person(Net.obj("xuid", "902", "gamertag", "Demo"));
    String path = "https://social.xboxlive.com/users/xuid(901)/people/friends/v2/xuid(902)";
    assertEquals(path, XboxSocial.relationUrl("901", p, XboxSocial.ADD));
    assertEquals("PUT", XboxSocial.verb(XboxSocial.ADD));
    p.incoming = true;
    assertEquals(path, XboxSocial.relationUrl("901", p, XboxSocial.ADD));
    assertEquals(
        path + "?deleteRelationships=friends", XboxSocial.relationUrl("901", p, XboxSocial.REMOVE));
    assertEquals("DELETE", XboxSocial.verb(XboxSocial.REMOVE));
    assertEquals(
        "https://social.xboxlive.com/users/me/suggestions/xuid(902)",
        XboxSocial.relationUrl("901", p, XboxSocial.DISMISS));
    assertEquals(
        "https://social.xboxlive.com/users/xuid(901)/people/favorites/xuids?method=add",
        XboxSocial.relationUrl("901", p, XboxSocial.FAVORITE));
    assertEquals(
        "peoplehub.xboxlive.com/users/me/people/friendrequests(received)/decoration/detail,preferredColor",
        FriendRequests.path(0));
    assertTrue(FriendRequests.path(1).contains("friendrequests(sent)"));
    assertTrue(FriendRequests.path(2).contains("/recommendations/"));
    assertTrue(FriendRequests.path(3).contains("/recentplayers/"));
    try {
      XboxSocial.relationUrl("902", p, 0);
      fail();
    } catch (IllegalArgumentException expected) {
    }
  }

  @Test
  public void requestTabs() throws Exception {
    Main m = local();
    Board b = m.b;
    m.social(1);
    Community s = m.community;
    m.key(0, 1, false);
    assertTrue(s.friendTabs);
    assertFalse(s.requests);
    m.key(1, 0, false);
    assertTrue(s.requests);
    String[] names = {
      "Astro Verde", "Nuvem#1212", "Pixel Da Lua", "Nova Azul", "Orbital#8802", "Sky Cart"
    };
    FriendRequests data = s.invitations;
    s.error = "";
    for (int g = 0; g < 4; g++) {
      JSONArray a = new JSONArray();
      for (int i = 0; i < names.length; i++) {
        if (i == 0 ? g != 0 : i == 1 ? g != 1 : i == 5 ? g != 3 : g != 2) continue;
        String uri = "https://example.invalid/test" + i;
        cache(b, uri, 160, "avatar" + (i + 5) + ".png");
        a.put(
            Net.obj(
                "xuid",
                "91" + i,
                "gamertag",
                names[i],
                "displayPicRaw",
                uri,
                "realName",
                i == 0 ? "Alex" : i == 1 ? "Luna" : "",
                "presenceState",
                "Offline"));
      }
      a.put(Net.obj("xuid", "100"));
      a.put(Net.obj("xuid", "xxx"));
      data.ingest(g, Net.obj("people", a), "100");
    }
    data.rebuild();
    assertEquals(1, s.pending());
    assertEquals(3, data.lists.get(2).size());
    assertTrue(data.lists.get(0).get(0).incoming);
    assertTrue(data.lists.get(1).get(0).requested);
    m.key(0, 1, false);
    m.key(0, 0, true);
    assertTrue(data.folded[0]);
    m.key(0, 0, true);
    m.key(0, 1, false);
    m.key(1, 0, false);
    assertEquals("Aceitar", s.requestAction(data.items.get(1), s.col));
    shot(b, "Solicitacoes");
    m.key(0, 0, true);
    android.app.AlertDialog confirm =
        org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
    assertTrue(confirm.isShowing());
    confirm.cancel();
    assertFalse(s.sending);
    assertEquals(1, s.pending());
    m.key(1, 0, false);
    assertEquals("Recusar", s.requestAction(data.items.get(1), s.col));
    m.key(0, 1, false);
    m.key(0, 1, false);
    m.key(1, 0, false);
    assertEquals("Cancelar solicitação", s.requestAction(data.items.get(3), s.col));
    m.key(0, 1, false);
    m.key(0, 1, false);
    assertEquals(3, data.items.get(s.index - 1).group);
    m.key(0, 0, true);
    assertFalse(data.folded[3]);
    m.key(0, 1, false);
    assertEquals("Sky Cart", data.items.get(s.index - 1).person.tag);
    m.key(0, 1, false);
    m.key(1, 0, false);
    assertEquals("Adicionar amigo", s.requestAction(data.items.get(s.index - 1), s.col));
    m.key(1, 0, false);
    assertEquals("Dispensar", s.requestAction(data.items.get(s.index - 1), s.col));
    m.key(0, 1, false);
    m.key(1, 0, false);
    shot(b, "Sugestoes");
    while (!s.friendTabs) m.key(0, -1, false);
    m.key(-1, 0, false);
    assertFalse(s.requests);
    m.io.shutdownNow();
  }

  @Test
  public void languages() throws Exception {
    Main m = local();
    assertEquals(1, Languages.resolve("auto", java.util.Locale.forLanguageTag("pt-PT")));
    assertEquals(3, Languages.resolve("auto", java.util.Locale.forLanguageTag("es-MX")));
    assertEquals(
        4,
        Languages.resolve(
            "auto", java.util.Locale.forLanguageTag("nl-NL"), java.util.Locale.CANADA_FRENCH));
    assertEquals(2, Languages.resolve("auto", java.util.Locale.forLanguageTag("nl-NL")));
    assertEquals(5, Languages.resolve("de", java.util.Locale.JAPAN));
    for (int j = 1; j < Languages.codes.length; j++) {
      m.loadLanguage(Languages.codes[j]);
      assertEquals(j, m.languageId);
      if (j > 2) {
        assertTrue(Languages.current.dict.length() > 300);
        assertFalse(m.t("Amigos", "Friends").equals("Friends"));
      }
    }
    m.visible = false;
    m.settings();
    m.hub.group = 3;
    m.setLanguage("es");
    assertEquals("Idioma", m.t("Idioma", "Language"));
    assertEquals("es", m.pref.getString("uiLanguage", ""));
    m.loadLanguage(m.pref.getString("uiLanguage", "auto"));
    assertEquals("Solicitudes", m.t("Solicitações", "Requests"));
    shot(m.b, "Idioma");
    m.key(0, 0, true);
    android.app.AlertDialog picker =
        org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
    assertTrue(picker.isShowing());
    assertEquals(14, picker.getListView().getCount());
    picker.cancel();
    m.setLanguage("auto");
    assertEquals("auto", m.pref.getString("uiLanguage", ""));
    assertEquals(1, m.languageId);
    m.io.shutdownNow();
  }
}
