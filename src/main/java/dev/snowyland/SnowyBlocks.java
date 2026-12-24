package dev.snowyland;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
public final class SnowyBlocks {
 private static final ResourceKey<Block> KEY=ResourceKey.create(Registries.BLOCK,Identifier.fromNamespaceAndPath(SnowyLand.MOD_ID,"frost_portal"));
 public static final Block FROST_PORTAL=Registry.register(BuiltInRegistries.BLOCK,KEY,new SnowyPortalBlock(BlockBehaviour.Properties.of().noCollision().noOcclusion().strength(-1.0F).setId(KEY)));
 private SnowyBlocks(){}
 public static void initialize(){ SnowyLand.LOGGER.info("Registered SnowyLand portal block"); }
}
