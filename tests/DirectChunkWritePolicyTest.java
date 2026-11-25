import ru.gravityforest.terrainmorph.core.DirectChunkWritePolicy;

public final class DirectChunkWritePolicyTest {
    public static void main(String[] args) {
        assertAllowed(true, false, "minecraft:stone", "minecraft:andesite");
        assertAllowed(true, false, "minecraft:dirt", "minecraft:tuff");
        assertDenied(false, false, "minecraft:stone", "minecraft:tuff");
        assertDenied(true, true, "minecraft:stone", "minecraft:tuff");
        assertDenied(true, false, "minecraft:chest", "minecraft:stone");
        assertDenied(true, false, "minecraft:stone", "minecraft:sand");
        assertDenied(true, false, "minecraft:stone", "minecraft:grass_block");
        assertDenied(true, false, "example:custom_stone", "minecraft:stone");
        assertDenied(true, false, "minecraft:stone", "minecraft:stone");
        assertDenied(true, false, null, "minecraft:stone");
        System.out.println("DirectChunkWritePolicyTest passed");
    }
    static void assertAllowed(boolean e,boolean n,String b,String a) {
        if(!DirectChunkWritePolicy.allows(e,n,b,a))throw new AssertionError("Allowed edit missing");
    }
    static void assertDenied(boolean e,boolean n,String b,String a) {
        if(DirectChunkWritePolicy.allows(e,n,b,a))throw new AssertionError("Unsafe edit accepted");
    }
}
