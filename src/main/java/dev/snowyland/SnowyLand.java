package dev.snowyland;
import net.fabricmc.api.ModInitializer;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
public final class SnowyLand implements ModInitializer {
 public static final String MOD_ID="snowyland";
 public static final Logger LOGGER=LoggerFactory.getLogger(MOD_ID);
 public static final ResourceKey<Level> FROZEN_LEVEL=ResourceKey.create(Registries.DIMENSION,Identifier.fromNamespaceAndPath(MOD_ID,"frozen"));
 public void onInitialize(){ SnowyBlocks.initialize(); SnowyPortalLogic.initialize(); LOGGER.info("SnowyLand initialized"); }
}
