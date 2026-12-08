package cn.interview.coach;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AudioMetricsTest {
    @Test
    void derivesRateAndLongPauseFromWaveform() {
        AudioMetrics metrics = AudioMetrics.inspect(sample(3, true))
                .summarize(new Bailian.AsrResult("先检查数据库连接池。", List.of("neutral")));
        assertThat(metrics.seconds()).isEqualTo(3.0);
        assertThat(metrics.longPauses()).isEqualTo(1);
        assertThat(metrics.charactersPerMinute()).isEqualTo(180);
        assertThat(metrics.emotions()).containsExactly("neutral");
    }

    @Test
    void rejectsSilenceAndMalformedWave() {
        assertThatThrownBy(() -> AudioMetrics.inspect(sample(1, false))).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> AudioMetrics.inspect(new byte[10])).isInstanceOf(ResponseStatusException.class);
    }

    static byte[] sample(int seconds, boolean voiced) {
        int rate = 16_000;
        int count = rate * seconds;
        ByteBuffer wave = ByteBuffer.allocate(44 + count * 2).order(ByteOrder.LITTLE_ENDIAN);
        wave.putInt(0x46464952).putInt(36 + count * 2).putInt(0x45564157)
                .putInt(0x20746d66).putInt(16).putShort((short) 1).putShort((short) 1)
                .putInt(rate).putInt(rate * 2).putShort((short) 2).putShort((short) 16)
                .putInt(0x61746164).putInt(count * 2);
        for (int i = 0; i < count; i++) {
            boolean silence = !voiced || (i >= rate && i < rate * 2);
            wave.putShort(silence ? 0 : (short) (i % 2 == 0 ? 1500 : -1500));
        }
        return wave.array();
    }
}
