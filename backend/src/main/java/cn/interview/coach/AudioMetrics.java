package cn.interview.coach;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;

record AudioMetrics(double seconds, double voicedRatio, int longPauses, int charactersPerMinute,
                    String clarity, List<String> emotions) {
    static final int SAMPLE_RATE = 16_000;
    static final int MAX_SECONDS = 90;
    private static final int FRAME_SAMPLES = 320;
    private static final int LONG_PAUSE_FRAMES = 35;

    record Wave(int frames, int voiceFrames, int longPauses, double seconds, double clippedRatio) {
        AudioMetrics summarize(Bailian.AsrResult asr) {
            long chars = asr.transcript().codePoints().filter(Character::isLetterOrDigit).count();
            double voicedRatio = (double) voiceFrames / frames;
            String clarity = clippedRatio > 0.01 ? "疑似削波，建议适当远离麦克风"
                    : voicedRatio < 0.25 ? "有效语音偏少，建议靠近麦克风并检查环境噪声"
                    : "音量正常，可回听检查发音与术语";
            return new AudioMetrics(Math.round(seconds * 10) / 10.0, Math.round(voicedRatio * 100) / 100.0,
                    longPauses, (int) Math.round(chars * 60 / seconds), clarity, asr.emotions());
        }
    }

    static Wave inspect(byte[] wav) {
        if (wav.length < 44) {
            throw invalid();
        }
        ByteBuffer data = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN);
        if (data.getInt(0) != 0x46464952 || data.getInt(8) != 0x45564157
                || data.getInt(12) != 0x20746d66 || data.getInt(16) != 16
                || data.getShort(20) != 1 || data.getShort(22) != 1 || data.getInt(24) != SAMPLE_RATE
                || data.getShort(32) != 2 || data.getShort(34) != 16 || data.getInt(36) != 0x61746164) {
            throw invalid();
        }
        int size = data.getInt(40);
        if (size != wav.length - 44 || (size & 1) != 0 || size < SAMPLE_RATE || size > SAMPLE_RATE * 2 * MAX_SECONDS) {
            throw invalid();
        }
        data.position(44);
        int samples = size / 2;
        int voiceFrames = 0;
        int frames = 0;
        int quietRun = 0;
        int pauses = 0;
        int clipped = 0;
        while (data.hasRemaining()) {
            double power = 0;
            int count = Math.min(FRAME_SAMPLES, data.remaining() / 2);
            for (int i = 0; i < count; i++) {
                int sample = data.getShort();
                power += (double) sample * sample;
                if (Math.abs(sample) >= 32_000) {
                    clipped++;
                }
            }
            frames++;
            if (Math.sqrt(power / count) >= 320) {
                if (voiceFrames > 0 && quietRun >= LONG_PAUSE_FRAMES) {
                    pauses++;
                }
                voiceFrames++;
                quietRun = 0;
            } else {
                quietRun++;
            }
        }
        if (voiceFrames < 5) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "录音音量过低，请重新录制");
        }
        return new Wave(frames, voiceFrames, pauses, (double) samples / SAMPLE_RATE, (double) clipped / samples);
    }

    private static ResponseStatusException invalid() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "请录制 0.5–90 秒的 16 kHz 单声道 WAV");
    }
}
