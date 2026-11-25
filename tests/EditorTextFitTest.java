import ru.gravityforest.terrainmorph.client.EditorTextFit;

public final class EditorTextFitTest {
    private static int checks;
    private static void check(boolean ok, String message) {
        checks++;
        if (!ok) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        java.util.function.ToIntFunction<String> font = text -> text.codePointCount(0,text.length())*6;
        for (int w=55; w<=208; w++) {
            for (String text : new String[] {"Параметры ▾", "Подбор блоков ›", "Пипетка HSV", "+ Блок",
                    "Взять палитру участка (Alt+B)", "Равные доли", "Порядок ΔOK"}) {
                EditorTextFit.Lines layout=EditorTextFit.buttonLines(text,w-10,21,font);
                check(layout.second()==null ? text.equals(layout.first())
                        : text.equals(layout.first()+" "+layout.second()), "Text disappeared: "+text);
                check(!layout.first().isBlank(),"Empty caption");
            }
            int left=EditorTextFit.firstButtonWidth(w,4,"+ Блок","Параметры ▾",font);
            check(left>=1 && left<w-4,"Invalid two-button layout "+w);
            check(w-left-4>=1,"Second button disappeared "+w);
        }
        EditorTextFit.Lines narrow=EditorTextFit.buttonLines("Подбор блоков ›",60,19,font);
        check(narrow.second()!=null,"Two-line button fitting is not used");
        EditorTextFit.Lines shortButton=EditorTextFit.buttonLines("Параметры ▾",55,16,font);
        check(shortButton.second()==null,"Short button unexpectedly wrapped");
        System.out.println("PASS: "+checks+" responsive caption assertions");
    }
}
