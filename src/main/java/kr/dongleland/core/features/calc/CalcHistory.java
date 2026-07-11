package kr.dongleland.core.features.calc;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/** 최근 계산 5건. 화면을 닫았다 열어도 유지되도록 공유 인스턴스로 둔다. */
public final class CalcHistory {

    public record Entry(String expression, String result) {
    }

    private static final int MAX = 5;
    private static final CalcHistory INSTANCE = new CalcHistory();

    private final Deque<Entry> entries = new ArrayDeque<>();

    private CalcHistory() {
    }

    public static CalcHistory get() {
        return INSTANCE;
    }

    public void add(String expression, String result) {
        entries.addFirst(new Entry(expression, result));
        while (entries.size() > MAX) {
            entries.removeLast();
        }
    }

    public List<Entry> recent() {
        return new ArrayList<>(entries);
    }
}
