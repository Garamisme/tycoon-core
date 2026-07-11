package kr.dongleland.core.features.calc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class CalcEngineTest {

    @ParameterizedTest(name = "{0} = {1}")
    @CsvSource(delimiter = '|', value = {
        "1+2*3        | 7",                 // 우선순위
        "(1+2)*3      | 9",                 // 괄호
        "10/4         | 2.5",               // 나눗셈 소수
        "-5+3         | -2",                // 선두 단항 마이너스
        "2*-3         | -6",                // 연산자 뒤 단항 마이너스
        "1.5M*3       | 4500000",           // M 접미사
        "2K+500       | 2500",              // K 접미사
        "1B/1M        | 1000",              // B, M 접미사
        "10%3         | 1",                 // 나머지(%)
        "((2))        | 2",                 // 중첩 괄호
        "1 + 2        | 3",                 // 공백 혼입
        "999B*999     | 998001000000000",  // 큰 수
        "0.5K         | 500",               // 소수 접미사
        "1-2-3        | -4",                // 연속 감산(좌결합)
        "2+3*4-1      | 13",                // 혼합 우선순위
        "1.5m*3       | 4500000",           // 소문자 접미사(대소문자 무시)
        "4,500,000    | 4500000",           // 천단위 쉼표 무시(결과 재입력)
        "1,000+1      | 1001",              // 쉼표 섞인 수식
    })
    void evaluatesExpressions(String expr, String expected) {
        CalcResult r = CalcEngine.evaluate(expr);
        assertTrue(r.ok, () -> "'" + expr + "' 는 성공해야 하는데 오류: " + r.errorMessage);
        assertEquals(0, new BigDecimal(expected.trim()).compareTo(r.value),
            () -> expr + " => " + r.value + " (기대값 " + expected.trim() + ")");
    }

    @ParameterizedTest(name = "오류: {0}")
    @ValueSource(strings = {
        "1++2",   // 연속 이항 연산자
        "(1+2",   // 괄호 불일치
        "1/0",    // 0 나누기
        "abc",    // 알 수 없는 문자
    })
    void rejectsInvalidExpressions(String expr) {
        CalcResult r = CalcEngine.evaluate(expr);
        assertFalse(r.ok, () -> "'" + expr + "' 는 오류여야 합니다.");
        assertNull(r.value);
        assertNotNull(r.errorMessage);
    }

    @Test
    void rejectsEmptyInput() {
        CalcResult r = CalcEngine.evaluate("");
        assertFalse(r.ok);
        assertNotNull(r.errorMessage);
    }

    @Test
    void rejectsWhitespaceOnlyInput() {
        CalcResult r = CalcEngine.evaluate("   ");
        assertFalse(r.ok);
        assertNotNull(r.errorMessage);
    }
}
