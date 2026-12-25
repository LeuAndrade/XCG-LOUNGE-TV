package tv.aurora;

import static tv.aurora.Net.*;

import java.nio.*;
import java.util.*;
import org.json.*;

// Xbox streaming input protocol. Keep the latest analog sample and preserve digital edges.
class Wire {
  interface Link {
    void send(String channel, String data, boolean binary);

    void keyboard(String title, String initial, int max);
  }

  final Link link;
  final int width, height;
  final String base = UUID.randomUUID().toString().replace("-", "");
  int serial, seq, buttons, hat, dx, dy, wheel, mouse;
  boolean changed, moved, ready;
  final float[] axes = new float[6];
  JSONObject transaction;
  String hello;

  Wire(Link l, int w, int h) {
    link = l;
    width = w;
    height = h;
  }

  String cv() {
    return base + "." + (++serial);
  }

  String id() {
    return UUID.randomUUID().toString();
  }

  void text(String channel, JSONObject o) {
    link.send(channel, o.toString(), false);
  }

  void message(String path, JSONObject body) {
    text(
        "message",
        obj(
            "type",
            "Message",
            "id",
            id(),
            "target",
            "/streaming/" + path,
            "content",
            body.toString(),
            "cv",
            cv()));
  }

  void open() {
    if (hello == null) hello = id();
    text("message", obj("type", "Handshake", "version", "messageV1", "id", hello, "cv", "0"));
  }

  void incoming(String value) {
    try {
      JSONObject p = new JSONObject(value);
      String type = val(p, "type");
      if (type.equals("HandshakeAck") && !ready) {
        ready = true;
        text(
            "control",
            obj(
                "message",
                "authorizationRequest",
                "accessKey",
                "4BDB3609-C1F1-4195-9B37-FEFF45DA8B8E"));
        text(
            "control",
            obj("message", "userRequestedResolutionUpdate", "resolutionAlias", "" + height));
        send(packet(8, 1).put((byte) 0));
        text("control", obj("message", "gamepadChanged", "gamepadIndex", 0, "wasAdded", true));
        message(
            "systemUi/configuration",
            obj("version", new JSONArray("[0,2,0]"), "systemUis", new JSONArray("[10]")));
        message("properties/clientappinstallidchanged", obj("clientAppInstallId", id()));
        message("characteristics/orientationchanged", obj("orientation", 0));
        message("characteristics/touchinputenabledchanged", obj("touchInputEnabled", false));
        message("characteristics/clientdevicecapabilities", obj());
        message(
            "characteristics/dimensionschanged",
            obj(
                "horizontal",
                width,
                "vertical",
                height,
                "preferredWidth",
                width,
                "preferredHeight",
                height,
                "safeAreaLeft",
                0,
                "safeAreaTop",
                0,
                "safeAreaRight",
                width,
                "safeAreaBottom",
                height,
                "supportsCustomResolution",
                true));
        text("control", obj("message", "videoKeyframeRequested", "ifrRequested", true));
        changed = true;
      } else if (type.equals("TransactionStart")) {
        if (val(p, "target").endsWith("/ShowVirtualKeyboard")) {
          transaction = p;
          JSONObject payload = new JSONObject(p.optString("content", "{}"));
          link.keyboard(
              val(payload, "TitleText"),
              val(payload, "DefaultText"),
              payload.optInt("MaxLength", 0));
        } else if (val(p, "target").startsWith("/streaming/")
            && !val(p, "target").contains("/systemUi/")) {
          text(
              "message",
              obj(
                  "type",
                  "TransactionComplete",
                  "id",
                  val(p, "id"),
                  "content",
                  "",
                  "cv",
                  val(p, "cv") + ".1"));
        } else
          text(
              "message",
              obj("type", "Unhandled", "id", val(p, "id"), "target", val(p, "target"), "cv", cv()));
      } else if (type.equals("SenderCancel")) transaction = null;
    } catch (Exception ignored) {
    }
  }

  void type(String value) {
    if (transaction != null) {
      text(
          "message",
          obj(
              "type",
              value == null ? "ReceiverCancel" : "TransactionComplete",
              "id",
              val(transaction, "id"),
              "cv",
              val(transaction, "cv") + ".1",
              "content",
              value == null ? "" : obj("Text", value).toString()));
      transaction = null;
      return;
    }
    if (value == null) return;
    for (char c : value.toCharArray()) {
      int key =
          c == ' '
              ? 32
              : c == '.'
                  ? 190
                  : c == ',' ? 188 : c == '-' ? 189 : c == '\n' ? 13 : Character.toUpperCase(c);
      if (key > 255) continue;
      boolean shift = Character.isUpperCase(c);
      ByteBuffer b = packet(64, shift ? 13 : 7).put((byte) (shift ? 4 : 2));
      if (shift) key(b, 16, 1);
      key(b, key, 1);
      key(b, key, 0);
      if (shift) key(b, 16, 0);
      send(b);
    }
  }

  void key(ByteBuffer b, int v, int on) {
    b.put((byte) 2).put((byte) on).put((byte) v);
  }

  ByteBuffer packet(int type, int n) {
    return ByteBuffer.allocate(14 + n)
        .order(ByteOrder.LITTLE_ENDIAN)
        .putShort((short) type)
        .putInt(seq++)
        .putDouble(System.nanoTime() / 1000000.);
  }

  void send(ByteBuffer b) {
    link.send("input", Base64.getEncoder().encodeToString(b.array()), true);
  }

  void reset() {
    buttons = hat = dx = dy = wheel = mouse = 0;
    Arrays.fill(axes, 0f);
    changed = moved = true;
    tick();
  }

  void tick() {
    if (!ready) return;
    if (changed) {
      changed = false;
      int m = buttons | hat;
      ByteBuffer b = packet(2, 24).put((byte) 1).put((byte) 0).putShort((short) m);
      int physical =
          ((m >> 8) & 15)
              | ((m & 12) << 2)
              | ((m & 0xc000) >> 8)
              | ((m & 0x3000) >> 4)
              | ((m & 2) << 9)
              | ((m & 240) << 8);
      for (int i = 0; i < 6; i++) {
        float f = Math.max(i < 4 ? -1 : 0, Math.min(1, axes[i]));
        if (Math.abs(f) < .08) f = 0;
        if (f != 0) physical |= 1 << (i < 4 ? 18 + i : 12 + i);
        b.putShort((short) (f * (i < 4 ? 32767 : 65535)));
      }
      send(b.putInt(physical).putInt(0));
    }
    if (moved) {
      send(
          packet(32, 19)
              .put((byte) 1)
              .putInt(dx)
              .putInt(dy)
              .putInt(0)
              .putInt(wheel)
              .put((byte) mouse)
              .put((byte) 1));
      dx = dy = wheel = 0;
      moved = false;
    }
  }
}
