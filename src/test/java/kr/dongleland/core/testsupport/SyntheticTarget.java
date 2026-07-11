package kr.dongleland.core.testsupport;

/**
 * 테스트용 합성 대상. {@code syn} 은 H1 대상과 같은 형태 {@code (long, int, Object)} 의
 * 인스턴스 메서드이며, 루프/분기를 포함해 자체 스택맵 프레임을 갖는다.
 */
public class SyntheticTarget {

    public String trace = "";

    public void syn(long window, int action, Object event) {
        for (int i = 0; i < action; i++) {
            trace += i;
        }
        if (event != null) {
            trace += "x";
        }
    }
}
