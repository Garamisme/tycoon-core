package kr.dongleland.core.features.whisper;

/** 대화방 한 줄. {@code timeMillis} 는 클라이언트 수신 시각(서버가 시각을 주지 않음). */
public record WhisperMessage(Direction direction, String text, long timeMillis) {
}
