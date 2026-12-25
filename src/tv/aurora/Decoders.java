package tv.aurora;

import android.media.*;
import android.os.Build;
import android.view.Surface;
import java.nio.ByteBuffer;
import java.util.*;
import org.webrtc.*;

final class Decoders implements VideoDecoderFactory {
  final HardwareVideoDecoderFactory hw;
  final int mode;
  final Surface surface;
  final EglBase.Context egl;
  final Runnable directFrame;
  final Runnable failed;
  volatile int width, height, frames;

  Decoders(EglBase.Context egl, Surface surface, int mode, Runnable frame, Runnable failed) {
    this.egl = egl;
    this.mode = mode;
    this.surface = surface;
    this.directFrame = frame;
    this.failed = failed;
    hw = new HardwareVideoDecoderFactory(egl);
  }

  public VideoCodecInfo[] getSupportedCodecs() {
    ArrayList<VideoCodecInfo> list = new ArrayList<>();
    for (VideoCodecInfo c : hw.getSupportedCodecs())
      if ("H264".equalsIgnoreCase(c.name)) list.add(c);
    return list.toArray(new VideoCodecInfo[0]);
  }

  public VideoDecoder createDecoder(VideoCodecInfo info) {
    if (!"H264".equalsIgnoreCase(info.name)) return null;
    if (mode == 0) return hw.createDecoder(info);
    return mode == 1 ? new FastDecoder() : new SurfaceDecoder();
  }

  final class FastDecoder extends Codec {
    FastDecoder() {
      super(false);
    }
  }

  final class SurfaceDecoder extends Codec {
    SurfaceDecoder() {
      super(true);
    }
  }

  abstract class Codec implements VideoDecoder {
    final boolean direct;
    MediaCodec codec;
    SurfaceTextureHelper helper;
    Surface output;
    Thread drain;
    volatile boolean running;

    Codec(boolean direct) {
      this.direct = direct;
    }

    public String getImplementationName() {
      return direct ? "SurfaceDecoder" : "FastDecoder";
    }

    public VideoCodecStatus initDecode(Settings s, Callback cb) {
      try {
        width = s.width;
        height = s.height;
        if (direct) {
          output = surface;
          if (output == null || !output.isValid()) throw new IllegalStateException();
        } else {
          helper = SurfaceTextureHelper.create("AuroraTexture", egl);
          helper.setTextureSize(width, height);
          output = new Surface(helper.getSurfaceTexture());
          helper.startListening(
              frame -> {
                if (running) cb.onDecodedFrame(frame, null, null);
              });
        }
        for (android.media.MediaCodecInfo i :
            new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos()) {
          String name = i.getName().toLowerCase(Locale.ROOT);
          if (i.isEncoder()
              || (Build.VERSION.SDK_INT >= 29
                  ? !i.isHardwareAccelerated()
                  : name.startsWith("omx.google")
                      || name.startsWith("c2.android")
                      || name.contains(".sw."))) continue;
          if (!Arrays.asList(i.getSupportedTypes()).contains("video/avc")) continue;
          try {
            MediaFormat f = MediaFormat.createVideoFormat("video/avc", width, height);
            f.setInteger(MediaFormat.KEY_PRIORITY, 0);
            f.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, Math.max(1048576, width * height));
            if (Build.VERSION.SDK_INT >= 30
                && i.getCapabilitiesForType("video/avc").isFeatureSupported("low-latency"))
              f.setInteger("low-latency", 1);
            codec = MediaCodec.createByCodecName(i.getName());
            codec.configure(f, output, null, 0);
            codec.start();
            break;
          } catch (Exception bad) {
            if (codec != null) codec.release();
            codec = null;
          }
        }
        if (codec == null) throw new IllegalStateException();
        running = true;
        drain = new Thread(this::read, "AuroraDrain");
        drain.start();
        return VideoCodecStatus.OK;
      } catch (Exception e) {
        release();
        failed.run();
        return VideoCodecStatus.ERROR;
      }
    }

    void read() {
      MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
      try {
        while (running) {
          int n = codec.dequeueOutputBuffer(info, 8000);
          if (n == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
            MediaFormat f = codec.getOutputFormat();
            width = f.getInteger("width");
            height = f.getInteger("height");
            if (helper != null) helper.setTextureSize(width, height);
          }
          if (n >= 0) {
            boolean render = info.size > 0;
            codec.releaseOutputBuffer(n, render);
            if (render) {
              frames++;
              if (direct && frames == 1) directFrame.run();
            }
          }
        }
      } catch (Exception e) {
        if (running) failed.run();
      }
    }

    public VideoCodecStatus decode(EncodedImage image, DecodeInfo info) {
      if (!running) return VideoCodecStatus.UNINITIALIZED;
      try {
        int slot = codec.dequeueInputBuffer(8000);
        if (slot < 0) return VideoCodecStatus.NO_OUTPUT;
        ByteBuffer data = image.buffer.duplicate(), dest = codec.getInputBuffer(slot);
        int n = data.remaining();
        dest.clear();
        dest.put(data);
        codec.queueInputBuffer(slot, 0, n, image.captureTimeNs / 1000, 0);
        return VideoCodecStatus.OK;
      } catch (Exception e) {
        failed.run();
        return VideoCodecStatus.ERROR;
      }
    }

    public VideoCodecStatus release() {
      running = false;
      try {
        if (drain != null) drain.join(1000);
      } catch (InterruptedException ignored) {
      }
      if (codec != null) {
        try {
          codec.stop();
        } catch (Exception ignored) {
        }
        codec.release();
        codec = null;
      }
      if (helper != null) {
        helper.stopListening();
        if (output != null) output.release();
        helper.dispose();
        helper = null;
      }
      return VideoCodecStatus.OK;
    }
  }
}
