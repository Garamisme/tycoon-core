package kr.dongleland.core.features.calc;

import java.math.BigDecimal;

/**
 * 계산 결과. 파싱/평가 실패 시 예외 대신 이 값을 반환한다(UI가 그대로 표시).
 *
 * <p>{@code ok == true} 이면 {@link #value} 가 채워지고 {@link #errorMessage} 는 null,
 * {@code ok == false} 이면 그 반대다.
 */
public final class CalcResult {

    public final boolean ok;
    public final BigDecimal value;
    public final String errorMessage;

    private CalcResult(boolean ok, BigDecimal value, String errorMessage) {
        this.ok = ok;
        this.value = value;
        this.errorMessage = errorMessage;
    }

    public static CalcResult ok(BigDecimal value) {
        return new CalcResult(true, value, null);
    }

    public static CalcResult error(String message) {
        return new CalcResult(false, null, message);
    }

    @Override
    public String toString() {
        return ok
            ? "CalcResult{ok, value=" + value + "}"
            : "CalcResult{error, message=" + errorMessage + "}";
    }
}
