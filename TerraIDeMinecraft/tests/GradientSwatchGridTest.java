import ru.gravityforest.terrainmorph.client.GradientSwatchGrid;

public final class GradientSwatchGridTest {
    public static void main(String[] args) {
        for(int width=40;width<=140;width+=5)for(int height=55;height<=160;height+=7) {
            for(int count=1;count<=24;count++) {
                GradientSwatchGrid.Layout layout=GradientSwatchGrid.layout(width,height,count);
                if(layout.columns()*layout.rows()<count)throw new AssertionError("Missing swatches");
                for(int i=0;i<count;i++) {
                    GradientSwatchGrid.Cell cell=GradientSwatchGrid.cell(layout,width,height,i);
                    if(cell.x()<0 || cell.y()<0 || cell.width()<1 || cell.height()<1
                            || cell.x()+cell.width()>width || cell.y()+cell.height()>height)
                        throw new AssertionError("Swatch clipped");
                    for(int j=i+1;j<count;j++) {
                        GradientSwatchGrid.Cell other=GradientSwatchGrid.cell(layout,width,height,j);
                        if(cell.x()<other.x()+other.width() && cell.x()+cell.width()>other.x()
                                && cell.y()<other.y()+other.height() && cell.y()+cell.height()>other.y())
                            throw new AssertionError("Overlapping swatches");
                    }
                }
            }
        }
        System.out.println("GradientSwatchGridTest OK");
    }
}
