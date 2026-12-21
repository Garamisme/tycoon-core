package kr.tycoon.client.features.calc;

import kr.tycoon.client.I18n;
import java.math.BigDecimal;
import java.math.MathContext;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * 수식 계산 엔진. 파이프라인: Tokenizer → Shunting-yard(중위→후위) → BigDecimal 평가.
 *
 * <p>지원: {@code + - * / % ( )}, 단항 마이너스, 소수, 대소문자 무시 K/M/B 접미사
 * ({@code 1.5M} → 1500000). 나눗셈/나머지는 {@link MathContext#DECIMAL64 16자리} 정밀도이고
 * 0으로 나누면 오류 결과. 외부 라이브러리 없음, 게임 의존 없음.
 */
public final class CalcEngine {

    private static final MathContext MC = new MathContext(16);

    private CalcEngine() {
    }

    public static CalcResult evaluate(String input) {
        try {
            // 천단위 구분 쉼표는 파싱 전에 제거 (토큰 단계에서 건너뛰면 숫자가 쪼개져 NUM NUM 오류가 남)
            List<Token> tokens = tokenize(input == null ? "" : input.replace(",", ""));
            if (tokens.isEmpty()) {
                return CalcResult.error(I18n.tr("빈 수식입니다."));
            }
            List<Token> rpn = toRpn(tokens);
            return CalcResult.ok(evalRpn(rpn));
        } catch (CalcException e) {
            return CalcResult.error(e.getMessage());
        }
    }

    // ------------------------------------------------------------------ tokens
    private enum Type { NUM, PLUS, MINUS, MUL, DIV, MOD, UMINUS, LPAREN, RPAREN }

    private static final class Token {
        final Type type;
        final BigDecimal value; // NUM 전용, 나머지는 null

        Token(Type type, BigDecimal value) {
            this.type = type;
            this.value = value;
        }

        Token(Type type) {
            this(type, null);
        }
    }

    /** 내부 전용: 파싱/평가 실패를 evaluate()에서 CalcResult.error 로 변환한다. */
    private static final class CalcException extends RuntimeException {
        CalcException(String message) {
            super(message);
        }
    }

    // --------------------------------------------------------------- tokenizer
    private static List<Token> tokenize(String input) {
        List<Token> out = new ArrayList<>();
        int i = 0;
        int n = input.length();
        while (i < n) {
            char c = input.charAt(i);
            if (Character.isWhitespace(c)) {
                i++;
            } else if (c == '(') {
                out.add(new Token(Type.LPAREN));
                i++;
            } else if (c == ')') {
                out.add(new Token(Type.RPAREN));
                i++;
            } else if (c == '+') {
                out.add(new Token(Type.PLUS));
                i++;
            } else if (c == '-') {
                out.add(new Token(Type.MINUS));
                i++;
            } else if (c == '*') {
                out.add(new Token(Type.MUL));
                i++;
            } else if (c == '/') {
                out.add(new Token(Type.DIV));
                i++;
            } else if (c == '%') {
                out.add(new Token(Type.MOD));
                i++;
            } else if (c == '.' || Character.isDigit(c)) {
                i = readNumber(input, i, out);
            } else {
                throw new CalcException(I18n.tr("알 수 없는 문자: '%s'", c));
            }
        }
        return out;
    }

    /** 숫자 리터럴(+ 선택적 K/M/B 접미사)을 읽어 토큰을 추가하고 다음 위치를 반환. */
    private static int readNumber(String input, int start, List<Token> out) {
        int i = start;
        int n = input.length();
        boolean seenDot = false;
        while (i < n) {
            char d = input.charAt(i);
            if (Character.isDigit(d)) {
                i++;
            } else if (d == '.') {
                if (seenDot) {
                    throw new CalcException(I18n.tr("숫자에 소수점이 두 개 있습니다."));
                }
                seenDot = true;
                i++;
            } else {
                break;
            }
        }
        String numStr = input.substring(start, i);
        if (numStr.equals(".")) {
            throw new CalcException(I18n.tr("잘못된 숫자: '.'"));
        }
        BigDecimal value;
        try {
            value = new BigDecimal(numStr);
        } catch (NumberFormatException e) {
            throw new CalcException(I18n.tr("잘못된 숫자: ") + numStr);
        }
        if (i < n) {
            BigDecimal mult = suffixMultiplier(input.charAt(i));
            if (mult != null) {
                value = value.multiply(mult);
                i++;
            }
        }
        out.add(new Token(Type.NUM, value));
        return i;
    }

    private static BigDecimal suffixMultiplier(char c) {
        return switch (Character.toLowerCase(c)) {
            case 'k' -> new BigDecimal("1000");
            case 'm' -> new BigDecimal("1000000");
            case 'b' -> new BigDecimal("1000000000");
            default -> null;
        };
    }

    // ------------------------------------------------------------ shunting-yard
    private static List<Token> toRpn(List<Token> tokens) {
        List<Token> output = new ArrayList<>();
        Deque<Token> ops = new ArrayDeque<>();
        boolean expectOperand = true; // 시작/'('/연산자 뒤에는 피연산자가 와야 한다

        for (Token t : tokens) {
            switch (t.type) {
                case NUM -> {
                    if (!expectOperand) {
                        throw new CalcException(I18n.tr("연산자가 필요합니다."));
                    }
                    output.add(t);
                    expectOperand = false;
                }
                case LPAREN -> {
                    if (!expectOperand) {
                        throw new CalcException(I18n.tr("'(' 앞에 연산자가 필요합니다."));
                    }
                    ops.push(t);
                    expectOperand = true;
                }
                case RPAREN -> {
                    if (expectOperand) {
                        throw new CalcException(I18n.tr("')' 앞에 피연산자가 없습니다."));
                    }
                    boolean matched = false;
                    while (!ops.isEmpty()) {
                        if (ops.peek().type == Type.LPAREN) {
                            matched = true;
                            break;
                        }
                        output.add(ops.pop());
                    }
                    if (!matched) {
                        throw new CalcException(I18n.tr("괄호가 맞지 않습니다."));
                    }
                    ops.pop(); // '(' 제거
                    expectOperand = false;
                }
                case PLUS, MINUS, MUL, DIV, MOD -> {
                    Type opType = t.type;
                    if (expectOperand) {
                        // 피연산자 자리에서는 단항 마이너스만 허용 (단항 플러스 미지원 → 1++2 오류)
                        if (opType == Type.MINUS) {
                            opType = Type.UMINUS;
                        } else {
                            throw new CalcException(I18n.tr("피연산자가 필요합니다."));
                        }
                    }
                    Token op = new Token(opType);
                    while (!ops.isEmpty() && ops.peek().type != Type.LPAREN
                            && shouldPop(op.type, ops.peek().type)) {
                        output.add(ops.pop());
                    }
                    ops.push(op);
                    expectOperand = true;
                }
                default -> throw new CalcException(I18n.tr("내부 오류: ") + t.type);
            }
        }

        if (expectOperand) {
            throw new CalcException(I18n.tr("수식이 완성되지 않았습니다."));
        }
        while (!ops.isEmpty()) {
            Token top = ops.pop();
            if (top.type == Type.LPAREN) {
                throw new CalcException(I18n.tr("괄호가 맞지 않습니다."));
            }
            output.add(top);
        }
        return output;
    }

    private static int precedence(Type t) {
        return switch (t) {
            case UMINUS -> 4;
            case MUL, DIV, MOD -> 3;
            case PLUS, MINUS -> 2;
            default -> 0;
        };
    }

    private static boolean shouldPop(Type incoming, Type top) {
        int pi = precedence(incoming);
        int pt = precedence(top);
        boolean rightAssociative = incoming == Type.UMINUS; // 단항 마이너스만 우결합
        return rightAssociative ? pt > pi : pt >= pi;
    }

    // -------------------------------------------------------------- evaluation
    private static BigDecimal evalRpn(List<Token> rpn) {
        Deque<BigDecimal> stack = new ArrayDeque<>();
        for (Token t : rpn) {
            switch (t.type) {
                case NUM -> stack.push(t.value);
                case UMINUS -> {
                    if (stack.isEmpty()) {
                        throw new CalcException(I18n.tr("수식 오류"));
                    }
                    stack.push(stack.pop().negate());
                }
                case PLUS, MINUS, MUL, DIV, MOD -> {
                    if (stack.size() < 2) {
                        throw new CalcException(I18n.tr("수식 오류"));
                    }
                    BigDecimal b = stack.pop();
                    BigDecimal a = stack.pop();
                    stack.push(apply(t.type, a, b));
                }
                default -> throw new CalcException(I18n.tr("내부 오류: ") + t.type);
            }
        }
        if (stack.size() != 1) {
            throw new CalcException(I18n.tr("수식 오류"));
        }
        return stack.pop();
    }

    private static BigDecimal apply(Type op, BigDecimal a, BigDecimal b) {
        return switch (op) {
            case PLUS -> a.add(b);
            case MINUS -> a.subtract(b);
            case MUL -> a.multiply(b);
            case DIV -> {
                if (b.signum() == 0) {
                    throw new CalcException(I18n.tr("0으로 나눌 수 없습니다."));
                }
                yield a.divide(b, MC);
            }
            case MOD -> {
                if (b.signum() == 0) {
                    throw new CalcException(I18n.tr("0으로 나눌 수 없습니다."));
                }
                yield a.remainder(b, MC);
            }
            default -> throw new CalcException(I18n.tr("내부 오류: ") + op);
        };
    }
}
