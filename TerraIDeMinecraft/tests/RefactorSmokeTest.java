package ru.gravityforest.terrainmorph.client;

import java.util.*;
import ru.gravityforest.terrainmorph.core.BrushFootprint;

public final class RefactorSmokeTest {
    private static long checks;
    private static void check(boolean value, String reason) {
        checks++;
        if(!value) throw new AssertionError(reason);
    }
    public static void main(String[] args) {
        int totalTools=0;
        String[] shapes={"circle","oval","square","rectangle","diamond"};
        for(int category=0;category<ToolCatalog.CATEGORIES.length;category++) {
            String categoryName=ToolCatalog.CATEGORIES[category];
            for(ToolCatalog.Tool t:ToolCatalog.forCategory(categoryName)) {
                totalTools++;
                for(String shape:shapes) {
                    int[] sliders=ToolSliderCatalog.activeSliders(t.id,categoryName,shape);
                    check(sliders.length>=2,"empty: "+t.id);
                    check(sliders[0]==0&&sliders[1]==1,"missing common sliders: "+t.id);
                    check(Arrays.stream(sliders).noneMatch(x->x==4),"obsolete depth slider: "+t.id);
                    check(sliders[sliders.length-1]==17 || !BrushFootprint.needsSecondRadius(shape)
                            || java.util.Arrays.stream(sliders).anyMatch(x->x==17), "second radius: "+t.id);
                    check(Arrays.stream(sliders).distinct().count()==sliders.length,"duplicate: "+t.id+" "+shape);
                    for(int i:sliders) {
                        String name=ToolSliderCatalog.sliderName(i,shape);
                        check(!name.isBlank(),"no slider label");
                        check(!ToolSliderCatalog.sliderHint(i,t.id).isBlank(),"no hint");
                        check(ToolSliderCatalog.detailedSliderHelp(i,t.id,shape,t.title).contains(t.title),"no detailed help");
                    }
                }
            }
        }
        check(totalTools==32,"catalog count: "+totalTools);
        int[] state={48,55,12,25,-64,320,1,8,7,1};
        NatureProfileStore profiles = new NatureProfileStore();
        profiles.save("nature_moss",state);
        state[1]=0;
        check(profiles.load("nature_moss")[1]==55,"save alias");
        int[] returned=profiles.load("nature_moss");
        returned[1]=99;
        check(profiles.load("nature_moss")[1]==55,"load alias");
        profiles.clear();
        check(profiles.load("nature_moss")==null,"clear");
        EditorOperationFeedback.operations().clear();
        check(EditorOperationFeedback.capture("[TerraIDE:nature_moss] Кисть: изменено 16 блоков"),"moss capture");
        check(EditorOperationFeedback.operations().size()==1,"operation count");
        check(EditorOperationFeedback.operations().get(0).changedBlocks()==16,"changed count");
        check(EditorOperationFeedback.capture("[TerraIDE:undo] Отмена 16 блоков"),"undo capture");
        check(EditorOperationFeedback.operations().currentIndex()==-1,"undo index");
        check(EditorOperationFeedback.capture("[TerraIDE:redo] Повтор 16 блоков"),"redo capture");
        check(EditorOperationFeedback.operations().currentIndex()==0,"redo index");
        check(EditorOperationFeedback.capture("[TerraIDE:biome] Биом изменён"),"biome messages should be consumed, not sent to chat");
        check(EditorOperationFeedback.biomeFeedback().equals("Биом изменён"),"biome status");
        EditorOperationFeedback.biomeRequested();
        check(EditorOperationFeedback.biomeFeedback().contains("ожидается"),"biome pending");
        for(int i=0;i<100;i++)EditorOperationFeedback.rememberPaintBlock("minecraft:block"+i);
        check(EditorOperationFeedback.recentBlocks().size()==64,"recent bounds");
        EditorOperationFeedback.rememberPaintBlock("minecraft:block99");
        check(EditorOperationFeedback.recentBlocks().size()==64,"recent duplicate");
        check(EditorOperationFeedback.recentBlocks().getFirst().equals("minecraft:block99"),"recent ordering");
        check(EditorOperationFeedback.capture("[TerraIDE:clear_history] Готово"),"clear capture");
        check(EditorOperationFeedback.operations().size()==0,"history clear");
        check(EditorOperationFeedback.capture("[TerraIDe:biome] Старое сообщение"),"legacy feedback compatibility");
        System.out.println("PASS: "+checks+" UI/profile/feedback assertions, "+totalTools+" tools across 5 shapes");
    }
}
