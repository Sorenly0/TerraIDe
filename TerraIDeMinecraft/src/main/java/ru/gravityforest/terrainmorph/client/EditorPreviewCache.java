package ru.gravityforest.terrainmorph.client;
import java.util.*;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import ru.gravityforest.terrainmorph.core.*;
import static ru.gravityforest.terrainmorph.client.ToolCatalog.*;
import static ru.gravityforest.terrainmorph.client.EditorShortcuts.*;
import ru.gravityforest.terrainmorph.client.ToolCatalog.Tool;

/** Per-screen color previews: independently invalidated by their actual inputs. */
final class EditorPreviewCache {
    private List<String> cachedAuditStops = List.of();
    private long cachedAuditRevision = -1;
    private PerceptualPalette.Audit cachedAudit;
    private List<String> cachedPatchStops = List.of();
    private List<Integer> cachedPatchShares = List.of();
    private String cachedPatchTerrain = "";
    private int cachedPatchSize = -1, cachedPatchSeed, cachedPatchCols;
    private long cachedPatchRevision = -1;
    private int[] cachedPatchColors = new int[0];
    private List<GradientHelp.Match> cachedRecommendedMatches = List.of();
    private int cachedRecommendedColumns = -1, cachedRecommendedRows = -1;
    private int cachedRecommendedPatchSize = -1, cachedRecommendedSeed = -1;
    private String cachedRecommendedTerrain = "";
    private long cachedRecommendedRevision = -1;
    private int[] cachedRecommendedColors = new int[0];
    private int[] idealPreviewCache = new int[0];
    private int previewStartRgb = -1, previewEndRgb = -1;
    private String previewSpace = "";
    PerceptualPalette.Audit auditPalette(EditorSettings settings,java.util.function.Supplier<List<PerceptualPalette.Sample>> samples) {
        long revision = TexturePaletteAnalyzer.revision();
        if (cachedAudit == null || cachedAuditRevision != revision || !cachedAuditStops.equals(settings.gradientStops)) {
            cachedAudit = PerceptualPalette.audit(samples.get());
            cachedAuditStops = List.copyOf(settings.gradientStops);
            cachedAuditRevision = revision;
        }
        return cachedAudit;
    }

    int[] patchColors(EditorSettings settings,List<Integer> shares,int columns,int rows,java.util.function.ToIntFunction<String> color) {
        long revision = TexturePaletteAnalyzer.revision();
        if (cachedPatchCols != columns || cachedPatchColors.length != columns * rows
                || cachedPatchSize != settings.previewPatchSize || cachedPatchSeed != settings.natureSeed
                || cachedPatchRevision != revision || !cachedPatchTerrain.equals(settings.previewTerrain)
                || !cachedPatchStops.equals(settings.gradientStops) || !cachedPatchShares.equals(shares)) {
            int[] colors = new int[columns * rows];
            int[] palette = new int[settings.gradientStops.size()];
            for (int i = 0; i < palette.length; i++) palette[i] = 0xFF000000 | color.applyAsInt(settings.gradientStops.get(i));
            ru.gravityforest.terrainmorph.core.PalettePatchPreview.Prepared distribution =
                    ru.gravityforest.terrainmorph.core.PalettePatchPreview.prepare(
                            shares, settings.previewPatchSize, settings.natureSeed, settings.previewTerrain);
            for (int row = 0; row < rows; row++) for (int col = 0; col < columns; col++) {
                int index = distribution.pick(col, row);
                colors[row * columns + col] = index >= 0 && index < palette.length ? palette[index] : EditorPalette.PANEL;
            }
            cachedPatchColors = colors;
            cachedPatchCols = columns;
            cachedPatchSize = settings.previewPatchSize;
            cachedPatchSeed = settings.natureSeed;
            cachedPatchRevision = revision;
            cachedPatchTerrain = settings.previewTerrain;
            cachedPatchStops = List.copyOf(settings.gradientStops);
            cachedPatchShares = List.copyOf(shares);
        }
        return cachedPatchColors;
    }

    int[] recommendedPreviewColors(EditorSettings settings,List<GradientHelp.Match> helpMatches,int columns,int rows,java.util.function.ToIntFunction<String> color) {
        if (columns <= 0 || rows <= 0 || helpMatches.isEmpty()) return new int[0];
        long revision = TexturePaletteAnalyzer.revision();
        if (cachedRecommendedMatches != helpMatches
                || cachedRecommendedColumns != columns || cachedRecommendedRows != rows
                || cachedRecommendedPatchSize != settings.previewPatchSize || cachedRecommendedSeed != settings.natureSeed
                || cachedRecommendedRevision != revision || !cachedRecommendedTerrain.equals(settings.previewTerrain)) {
            int count = helpMatches.size();
            List<Integer> shares = new ArrayList<>(count);
            int[] palette = new int[count];
            for (int i = 0; i < count; i++) {
                shares.add(Math.max(1, count - i));
                palette[i] = 0xFF000000 | color.applyAsInt(helpMatches.get(i).id());
            }
            ru.gravityforest.terrainmorph.core.PalettePatchPreview.Prepared distribution =
                    ru.gravityforest.terrainmorph.core.PalettePatchPreview.prepare(
                            shares, Math.max(4, settings.previewPatchSize), settings.natureSeed + 31, settings.previewTerrain);
            int[] colors = new int[columns * rows];
            for (int row = 0; row < rows; row++) for (int col = 0; col < columns; col++) {
                int index = distribution.pick(col, row);
                colors[row * columns + col] = index >= 0 && index < count
                        ? palette[index] : EditorPalette.PANEL;
            }
            cachedRecommendedColors = colors;
            cachedRecommendedMatches = helpMatches;
            cachedRecommendedColumns = columns;
            cachedRecommendedRows = rows;
            cachedRecommendedPatchSize = settings.previewPatchSize;
            cachedRecommendedSeed = settings.natureSeed;
            cachedRecommendedRevision = revision;
            cachedRecommendedTerrain = settings.previewTerrain;
        }
        return cachedRecommendedColors;
    }

    int[] idealPreview(EditorSettings settings,int startRgb,int finalRgb,int width) {
        if(idealPreviewCache.length != width || previewStartRgb != startRgb || previewEndRgb != finalRgb
                || !previewSpace.equals(settings.rampSpace)) {
            idealPreviewCache=new int[Math.max(0,width)];
            previewStartRgb=startRgb;previewEndRgb=finalRgb;previewSpace=settings.rampSpace;
            for(int i=0;i<idealPreviewCache.length;i++)
                idealPreviewCache[i]=PerceptualPalette.interpolateRgb(startRgb,finalRgb,
                        i/(double)Math.max(1,idealPreviewCache.length-1),settings.rampSpace);
        }
        return idealPreviewCache;
    }

}
