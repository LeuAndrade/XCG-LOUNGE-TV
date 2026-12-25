package tv.aurora;

import static org.junit.Assert.*;

import java.nio.*;
import java.util.*;
import org.json.*;
import org.junit.*;

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner.class)
@org.robolectric.annotation.Config(sdk = 34, manifest = org.robolectric.annotation.Config.NONE)
public class ProtocolTest implements Wire.Link {
  String last, keyboard;
  byte[] frame;

  public void send(String channel, String data, boolean bin) {
    if (bin) frame = Base64.getDecoder().decode(data);
    else last = data;
  }

  public void keyboard(String t, String msg, int len) {
    keyboard = msg;
  }

  @Test
  public void packets() throws Exception {
    Wire wire = new Wire(this, 1920, 1080);
    wire.open();
    String first = last;
    wire.open();
    assertEquals(first, last);
    assertEquals("Handshake", new JSONObject(last).getString("type"));
    wire.incoming("{\"type\":\"HandshakeAck\"}");
    assertTrue(wire.ready);
    wire.buttons = 16;
    wire.axes[0] = 1;
    wire.changed = true;
    wire.tick();
    assertEquals(38, frame.length);
    ByteBuffer b = ByteBuffer.wrap(frame).order(ByteOrder.LITTLE_ENDIAN);
    assertEquals(2, b.getShort());
    assertEquals(16, b.getShort(16));
    assertEquals(32767, b.getShort(18));
    wire.incoming(
        Net.obj(
                "type",
                "TransactionStart",
                "id",
                "test",
                "cv",
                "id.1",
                "target",
                "/streaming/systemUi/messages/ShowVirtualKeyboard",
                "content",
                Net.obj("DefaultText", "ABC").toString())
            .toString());
    assertEquals("ABC", keyboard);
    wire.type("ação");
    assertEquals(
        "ação", new JSONObject(new JSONObject(last).getString("content")).getString("Text"));
  }

  @Test
  public void filters() throws Exception {
    assertEquals("acao", Main.norm("Ação"));
    assertEquals("01:03", Main.clock(63));
    assertEquals("—", Main.clock(-1));
  }

  @Test
  public void queue() throws Exception {
    assertArrayEquals(
        new int[] {17, 45},
        Session.queue(
            new JSONObject(
                "{\"waitingDetails\":{\"positionInQueue\":17,\"estimatedWaitInSeconds\":45}}")));
    assertArrayEquals(new int[] {-1, -1}, Session.queue(new JSONObject()));
    assertArrayEquals(
        new int[] {6, 35},
        Session.queue(
            Net.obj(
                "queuePosition",
                6,
                "estimatedAllocationTimeInSeconds",
                25,
                "estimatedProvisioningTimeInSeconds",
                10)));
  }

  @Test
  public void sdp() {
    String sdp =
        Session.limit(
            "m=audio 9 RTP/AVP 111\r\n"
                + "c=IN IP4 0.0.0.0\r\n"
                + "m=video 9 RTP/AVP 96\r\n"
                + "c=IN IP4 0.0.0.0\r\n",
            20,
            30);
    assertTrue(sdp.contains("b=AS:20000\r\na=framerate:30"));
    assertTrue(sdp.indexOf("b=AS:") > sdp.indexOf("m=video"));
  }

  @Test
  public void iceFormats() throws Exception {
    String c = "candidate:1 1 UDP 123456 192.0.2.4 40123 typ host";
    JSONObject item = Net.obj("candidate", "a=" + c + " tcptype passive", "sdpMLineIndex", "0");
    JSONArray inner = new JSONArray().put(item.toString()).put(item).put("a=end-of-candidates");
    JSONObject wrapper = Net.obj("exchangeResponse", Net.obj("candidates", inner).toString());
    JSONArray parsed = Signal.ice(wrapper);
    assertEquals(1, parsed.length());
    assertEquals(c, parsed.getJSONObject(0).getString("candidate"));
    assertEquals("0", parsed.getJSONObject(0).getString("sdpMid"));
    assertEquals(parsed.toString(), Signal.ice(Signal.outbound(parsed)).toString());
    assertEquals(0, Signal.ice(Net.obj("exchangeResponse", "[]")).length());
    assertEquals(0, Signal.ice(new JSONArray().put(c + "\r\nother")).length());
  }

  @Test
  public void negotiation() throws Exception {
    String sdp = "v=0\r\nm=video 9 RTP/AVP 96\r\nc=IN IP4 0.0.0.0\r\n";
    assertEquals(sdp, Signal.sdp(Net.obj("exchangeResponse", Net.obj("sdp", sdp).toString()), 0));
    assertEquals(sdp, Session.limit(sdp, 0, 60));
    assertEquals("", Signal.sdp(Net.obj("exchangeResponse", ""), 0));
  }

  @Test
  public void licensing() throws Exception {
    XboxLibrary x = new XboxLibrary();
    Store.Game g = new Store.Game("ABCDEFGHIJKL");
    g.price = "R$ 100,00";
    JSONObject title =
        Net.obj(
            "details", Net.obj("productId", g.id, "hasEntitlement", false, "isFreeInStore", false));
    JSONObject response = Net.obj("results", new JSONArray().put(title).put(title));
    x.titles(response, true);
    assertEquals(1, x.recent.size());
    x.titles(response, false);
    assertEquals(XboxLibrary.Access.UNKNOWN, x.state(g));
    x.licensesOK = true;
    assertEquals(XboxLibrary.Access.BUY, x.state(g));
    JSONObject license =
        Net.obj(
            "status",
            "Active",
            "productId",
            g.id,
            "acquisitionType",
            "Single",
            "productKind",
            "Game",
            "endDate",
            "2000-01-01T00:00:00Z");
    JSONObject page = Net.obj("items", new JSONArray().put(license));
    x.rights(page);
    assertTrue(x.owned.isEmpty());
    license.remove("endDate");
    license.put("trialData", Net.obj("isTrial", true));
    x.rights(page);
    assertEquals(XboxLibrary.Access.TRIAL, x.state(g));
    assertTrue(x.owned.isEmpty());
    license.remove("trialData");
    license.put("satisfiedByProductIds", new JSONArray().put("SUBSCRIPTION"));
    x.rights(page);
    assertEquals(XboxLibrary.Access.INCLUDED, x.state(g));
    assertTrue(x.owned.isEmpty());
    license.remove("satisfiedByProductIds");
    x.rights(page);
    assertEquals(XboxLibrary.Access.OWNED, x.state(g));
    x = new XboxLibrary();
    title.getJSONObject("details").put("hasEntitlement", true);
    x.titles(response, false);
    assertEquals(XboxLibrary.Access.INCLUDED, x.state(g));
    assertTrue(x.owned.isEmpty());
  }

  @Test
  public void delayedExchange() throws Exception {
    final int[] calls = {0};
    Session client =
        new Session(null, null, 720, 0, 60, false) {
          @Override
          JSONObject call(String path, Object data) throws Exception {
            if (calls[0]++ == 0) {
              assertNotNull(data);
              return Net.obj("exchangeResponse", "[]");
            }
            assertNull(data);
            return Net.obj(
                "exchangeResponse",
                new JSONArray()
                    .put(Net.obj("candidate", "candidate:2 1 udp 101 192.0.2.3 12345 typ host"))
                    .toString());
          }
        };
    try {
      assertEquals(1, new JSONArray(client.exchange("ice", Net.obj())).length());
      assertEquals(2, calls[0]);
    } finally {
      client.stop();
    }
  }

  @Test
  public void individualLicense() throws Exception {
    XboxLibrary full = new XboxLibrary(), title = new XboxLibrary();
    Store.Game g = new Store.Game("ABCD12345678");
    g.price = "R$ 200,00";
    title.licensesOK = true;
    title.titlesOK = true;
    title.locked.add(g.id);
    full.merge(g.id, title);
    assertEquals(XboxLibrary.Access.BUY, full.state(g));
    assertFalse(full.licensesOK);
    title = new XboxLibrary();
    title.playable.add(g.id);
    full.merge(g.id, title);
    assertEquals(XboxLibrary.Access.INCLUDED, full.state(g));
    assertFalse(full.locked.contains(g.id));
  }

  @Test
  public void avatarURLs() {
    String input = "http://images-eds.xboxlive.com/image?url=abc%2BD&amp;format=png";
    String expected = "https://images-eds-ssl.xboxlive.com/image?url=abc%2BD&format=png";
    assertEquals(expected, Art.url(input, 160));
    assertEquals(expected, Art.url(expected, 160));
    assertEquals("", Art.url("file:///private", 160));
    assertTrue(Art.url("https://store-images.s-microsoft.com/tile", 320).contains("w=320"));
  }

  @Test
  public void friendIdentity() {
    JSONObject raw =
        Net.obj(
            "xuid",
            "401",
            "gamertag",
            "Perfil",
            "realName",
            "Nome",
            "displayPicRaw",
            "//example.org/401",
            "presenceState",
            "Offline",
            "lastSeenDateTimeUtc",
            "2024-01-04T14:00:00.7891234Z",
            "titlePresence",
            Net.obj("titleName", "Minecraft"));
    SocialData.Person p = XboxSocial.people(Net.obj("people", new JSONArray().put(raw))).get("401");
    assertEquals("https://example.org/401", p.photo);
    assertTrue(p.status(false).startsWith("Visto pela última vez"));
    assertTrue(p.status(false).endsWith("Minecraft"));
    assertEquals("Nome", p.name);
    assertFalse(p.online);
    assertTrue(
        new SocialData.Person(Net.obj("detail", Net.obj("isFriendRequestReceived", true)))
            .incoming);
  }

  @Test
  public void achievementsAndPrivacy() {
    SocialData.Awards a = new SocialData.Awards();
    a.all.add(
        new SocialData.Medal(
            Net.obj(
                "name",
                "Águia",
                "progressState",
                "Achieved",
                "rewards",
                new JSONArray().put(Net.obj("value", "15", "type", "Gamerscore")),
                "rarity",
                Net.obj("currentCategory", "Rare", "currentPercentage", 3.14)),
            false));
    a.all.add(
        new SocialData.Medal(
            Net.obj(
                "name",
                "segunda",
                "progressState",
                "InProgress",
                "progression",
                Net.obj(
                    "requirements", new JSONArray().put(Net.obj("target", "40", "current", "10"))),
                "rewards",
                new JSONArray().put(Net.obj("value", "35", "type", "Gamerscore"))),
            false));
    a.complete = true;
    a.apply();
    assertEquals("1 / 2", a.count());
    assertEquals("15 / 50", a.score());
    a.order = 2;
    a.apply();
    assertEquals(25, a.shown.get(0).percent);
    a.filter = 2;
    a.apply();
    assertEquals(1, a.shown.size());
    assertEquals("1 / 2", a.count());
    a.filter = 0;
    a.query = "aguia";
    a.apply();
    assertEquals(1, a.shown.size());
    a.query = "";
    a.filter = 3;
    a.apply();
    assertEquals("Águia", a.shown.get(0).name);
    SocialData.Medal secret =
        new SocialData.Medal(
            Net.obj("isSecret", true, "name", "oculto", "description", "confidencial"), false);
    assertEquals("Conquista secreta", secret.name);
    assertFalse(secret.desc.contains("confidencial"));
  }
}
