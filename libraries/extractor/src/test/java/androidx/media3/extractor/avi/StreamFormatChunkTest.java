/*
 * Copyright 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package androidx.media3.extractor.avi;

import static com.google.common.truth.Truth.assertThat;

import androidx.media3.common.C;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.util.ParsableByteArray;
import androidx.media3.extractor.PositionHolder;
import androidx.media3.extractor.text.SubtitleParser;
import androidx.media3.test.utils.FakeExtractorInput;
import androidx.media3.test.utils.FakeExtractorOutput;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Tests for {@link StreamFormatChunk} HuffYUV (HFYU) recognition. */
@RunWith(AndroidJUnit4.class)
public final class StreamFormatChunkTest {

  private static final int FOURCC_HFYU_UPPER = 0x55594648;
  private static final int FOURCC_HFYU_LOWER = 0x75796668;
  private static final int FOURCC_UNKNOWN = 0x39393939;

  @Test
  public void parseFrom_videoHfyuUpper_returnsHuffyuvFormat() {
    byte[] bih = buildBitmapInfoHeader(320, 240, FOURCC_HFYU_UPPER);
    AviChunk chunk = StreamFormatChunk.parseFrom(C.TRACK_TYPE_VIDEO, new ParsableByteArray(bih));

    assertThat(chunk).isInstanceOf(StreamFormatChunk.class);
    StreamFormatChunk formatChunk = (StreamFormatChunk) chunk;
    assertThat(formatChunk.format.sampleMimeType).isEqualTo("video/x-huffyuv");
    assertThat(formatChunk.format.width).isEqualTo(320);
    assertThat(formatChunk.format.height).isEqualTo(240);
  }

  @Test
  public void parseFrom_videoHfyuLower_returnsHuffyuvFormat() {
    byte[] bih = buildBitmapInfoHeader(640, 480, FOURCC_HFYU_LOWER);
    AviChunk chunk = StreamFormatChunk.parseFrom(C.TRACK_TYPE_VIDEO, new ParsableByteArray(bih));

    assertThat(chunk).isInstanceOf(StreamFormatChunk.class);
    StreamFormatChunk formatChunk = (StreamFormatChunk) chunk;
    assertThat(formatChunk.format.sampleMimeType).isEqualTo("video/x-huffyuv");
    assertThat(formatChunk.format.width).isEqualTo(640);
    assertThat(formatChunk.format.height).isEqualTo(480);
  }

  @Test
  public void parseFrom_videoUnknownCompression_returnsNull() {
    byte[] bih = buildBitmapInfoHeader(320, 240, FOURCC_UNKNOWN);
    AviChunk chunk = StreamFormatChunk.parseFrom(C.TRACK_TYPE_VIDEO, new ParsableByteArray(bih));

    assertThat(chunk).isNull();
  }

  @Test
  public void aviExtractor_hfyuVideoAndMp3Audio_exposesBothTracks() throws Exception {
    byte[] aviData = buildMinimalHfyuMp3Avi();
    AviExtractor extractor =
        new AviExtractor(/* extractorFlags= */ 0, SubtitleParser.Factory.UNSUPPORTED);
    FakeExtractorOutput output = new FakeExtractorOutput();
    extractor.init(output);
    FakeExtractorInput input = new FakeExtractorInput.Builder().setData(aviData).build();
    PositionHolder positionHolder = new PositionHolder();

    while (!output.tracksEnded) {
      int result = extractor.read(input, positionHolder);
      if (result == AviExtractor.RESULT_SEEK) {
        input.setPosition((int) positionHolder.position);
      } else if (result == AviExtractor.RESULT_END_OF_INPUT) {
        break;
      }
    }

    assertThat(output.tracksEnded).isTrue();
    assertThat(output.trackOutputs.size()).isEqualTo(2);
    assertThat(output.trackOutputs.get(0).lastFormat.sampleMimeType).isEqualTo("video/x-huffyuv");
    assertThat(output.trackOutputs.get(0).lastFormat.width).isEqualTo(320);
    assertThat(output.trackOutputs.get(0).lastFormat.height).isEqualTo(240);
    assertThat(output.trackOutputs.get(1).lastFormat.sampleMimeType).isEqualTo(MimeTypes.AUDIO_MPEG);
  }

  private static byte[] buildBitmapInfoHeader(int width, int height, int compression) {
    ByteBuffer buf = ByteBuffer.allocate(40).order(ByteOrder.LITTLE_ENDIAN);
    buf.putInt(40); // biSize
    buf.putInt(width);
    buf.putInt(height);
    buf.putShort((short) 1); // biPlanes
    buf.putShort((short) 24); // biBitCount
    buf.putInt(compression);
    buf.putInt(0); // biSizeImage
    buf.putInt(0); // biXPelsPerMeter
    buf.putInt(0); // biYPelsPerMeter
    buf.putInt(0); // biClrUsed
    buf.putInt(0); // biClrImportant
    return buf.array();
  }

  private static byte[] buildMinimalHfyuMp3Avi() throws Exception {
    // avih (56 bytes)
    ByteBuffer avih = ByteBuffer.allocate(56).order(ByteOrder.LITTLE_ENDIAN);
    avih.putInt(40000); // microSecPerFrame (25fps)
    avih.putInt(0); // maxBytesPerSec
    avih.putInt(0); // paddingGranularity
    avih.putInt(0); // flags
    avih.putInt(1); // totalFrames
    avih.putInt(0); // initialFrames
    avih.putInt(2); // streams
    avih.putInt(0); // suggestedBufferSize
    avih.putInt(320); // width
    avih.putInt(240); // height

    // Video strl (vids + HFYU)
    ByteBuffer videoStrh = ByteBuffer.allocate(56).order(ByteOrder.LITTLE_ENDIAN);
    videoStrh.putInt(AviExtractor.FOURCC_vids);
    videoStrh.putInt(FOURCC_HFYU_UPPER); // fccHandler
    videoStrh.putInt(0); // flags
    videoStrh.putInt(0); // priority/language
    videoStrh.putInt(0); // initialFrames
    videoStrh.putInt(1); // scale
    videoStrh.putInt(25); // rate
    videoStrh.putInt(0); // start
    videoStrh.putInt(1); // length
    videoStrh.putInt(4096); // suggestedBufferSize
    videoStrh.putInt(0); // quality
    videoStrh.putInt(0); // sampleSize
    byte[] videoStrl =
        buildList(
            AviExtractor.FOURCC_strl,
            concat(
                buildChunk(AviExtractor.FOURCC_strh, videoStrh.array()),
                buildChunk(
                    AviExtractor.FOURCC_strf,
                    buildBitmapInfoHeader(320, 240, FOURCC_HFYU_UPPER))));

    // Audio strl (auds + MP3)
    ByteBuffer audioStrh = ByteBuffer.allocate(56).order(ByteOrder.LITTLE_ENDIAN);
    audioStrh.putInt(AviExtractor.FOURCC_auds);
    audioStrh.putInt(0); // fccHandler
    audioStrh.putInt(0); // flags
    audioStrh.putInt(0); // priority/language
    audioStrh.putInt(0); // initialFrames
    audioStrh.putInt(1152); // scale
    audioStrh.putInt(48000); // rate
    audioStrh.putInt(0); // start
    audioStrh.putInt(1); // length
    audioStrh.putInt(4096); // suggestedBufferSize
    audioStrh.putInt(0); // quality
    audioStrh.putInt(0); // sampleSize

    ByteBuffer waveFormat = ByteBuffer.allocate(18).order(ByteOrder.LITTLE_ENDIAN);
    waveFormat.putShort((short) 0x55); // WAVE_FORMAT_MPEGLAYER3
    waveFormat.putShort((short) 1); // channels
    waveFormat.putInt(48000); // samplesPerSec
    waveFormat.putInt(16000); // avgBytesPerSec
    waveFormat.putShort((short) 1); // blockAlign
    waveFormat.putShort((short) 0); // bitsPerSample
    waveFormat.putShort((short) 0); // cbSize

    byte[] audioStrl =
        buildList(
            AviExtractor.FOURCC_strl,
            concat(
                buildChunk(AviExtractor.FOURCC_strh, audioStrh.array()),
                buildChunk(AviExtractor.FOURCC_strf, waveFormat.array())));

    byte[] hdrl =
        buildList(
            AviExtractor.FOURCC_hdrl,
            concat(buildChunk(AviExtractor.FOURCC_avih, avih.array()), videoStrl, audioStrl));
    byte[] movi = buildList(AviExtractor.FOURCC_movi, new byte[0]);
    byte[] riffBody = concat(intToLe(AviExtractor.FOURCC_AVI_), hdrl, movi);
    return buildChunk(AviExtractor.FOURCC_RIFF, riffBody);
  }

  private static byte[] buildList(int listType, byte[] content) throws Exception {
    return buildChunk(AviExtractor.FOURCC_LIST, concat(intToLe(listType), content));
  }

  private static byte[] buildChunk(int fourcc, byte[] body) throws Exception {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    out.write(intToLe(fourcc));
    out.write(intToLe(body.length));
    out.write(body);
    if ((body.length & 1) == 1) {
      out.write(0);
    }
    return out.toByteArray();
  }

  private static byte[] intToLe(int value) {
    return ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array();
  }

  private static byte[] concat(byte[]... arrays) throws Exception {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    for (byte[] a : arrays) {
      out.write(a);
    }
    return out.toByteArray();
  }
}
