package dev.snowyland;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import java.util.Set;
public final class SnowyPortalLogic {
 private SnowyPortalLogic(){}
 public static void initialize(){ServerTickEvents.END_LEVEL_TICK.register(SnowyPortalLogic::tick);}
 private static void tick(ServerLevel level){
  for(ItemEntity item:level.getEntities(EntityType.ITEM,e->e.getItem().is(Items.SNOWBALL))){
   if(!item.isAlive())continue;
   Frame f=find(level,item.blockPosition());
   if(f!=null){item.discard();fill(level,f);}
  }
  for(ServerPlayer player:level.players()){
   if(player.isOnPortalCooldown()||!level.getBlockState(player.blockPosition()).is(SnowyBlocks.FROST_PORTAL))continue;
   boolean returning=level.dimension().equals(SnowyLand.FROZEN_LEVEL);
   ServerLevel target=level.getServer().getLevel(returning?Level.OVERWORLD:SnowyLand.FROZEN_LEVEL);
   if(target==null)continue;
   BlockPos landing=findSafeLanding(target);
   createPortal(target,landing);
   player.teleportTo(target,landing.getX()+0.5,landing.getY()+1,landing.getZ()+0.5,Set.of(),player.getYRot(),player.getXRot(),true);
   player.setPortalCooldown(80);
  }
 }
 private static BlockPos findSafeLanding(ServerLevel level){
  for(int r=0;r<=64;r++)for(int dx=-r;dx<=r;dx++)for(int dz=-r;dz<=r;dz++){
   if(Math.max(Math.abs(dx),Math.abs(dz))!=r)continue;
   for(int y=120;y>=0;y--){
    BlockPos floor=new BlockPos(dx,y,dz);
    if(level.getBlockState(floor).isSolid()&&level.getBlockState(floor.above()).isAir()&&level.getBlockState(floor.above(2)).isAir())return floor;
   }
  }
  return new BlockPos(0,63,0);
 }
 private static Frame find(ServerLevel l,BlockPos p){
  for(Direction.Axis a:new Direction.Axis[]{Direction.Axis.X,Direction.Axis.Z})
   for(int x=-2;x<=2;x++)for(int y=-2;y<=2;y++)for(int z=-2;z<=2;z++){
    BlockPos b=p.offset(x,y,z);if(valid(l,b,a))return new Frame(b,a);
   }
  return null;
 }
 private static boolean valid(ServerLevel l,BlockPos b,Direction.Axis a){
  for(int y=-1;y<=3;y++)for(int w=-1;w<=2;w++){
   boolean edge=y==-1||y==3||w==-1||w==2;
   BlockPos p=a==Direction.Axis.X?b.offset(0,y,w):b.offset(w,y,0);
   if(edge?!l.getBlockState(p).is(Blocks.SNOW_BLOCK):!l.getBlockState(p).isAir())return false;
  }return true;
 }
 private static void fill(ServerLevel l,Frame f){
  BlockState s=SnowyBlocks.FROST_PORTAL.defaultBlockState().setValue(SnowyPortalBlock.AXIS,f.axis);
  for(int y=0;y<3;y++)for(int w=0;w<2;w++)l.setBlock(f.base.offset(f.axis==Direction.Axis.X?0:w,y,f.axis==Direction.Axis.X?w:0),s,3);
 }
 private static void createPortal(ServerLevel l,BlockPos floor){
  // Avoid overwriting terrain: only build when the complete small footprint is clear above a solid floor.
  BlockPos base=floor.offset(0,1,0);
  for(int y=0;y<4;y++)for(int w=-1;w<=2;w++){
   BlockPos p=base.offset(0,y,w);
   if(!l.getBlockState(p).isAir()&&!l.getBlockState(p).is(SnowyBlocks.FROST_PORTAL))return;
  }
  for(int w=-1;w<=2;w++){l.setBlock(base.offset(0,0,w),Blocks.SNOW_BLOCK.defaultBlockState(),3);l.setBlock(base.offset(0,3,w),Blocks.SNOW_BLOCK.defaultBlockState(),3);}
  l.setBlock(base.offset(0,1,-1),Blocks.SNOW_BLOCK.defaultBlockState(),3);
  l.setBlock(base.offset(0,2,-1),Blocks.SNOW_BLOCK.defaultBlockState(),3);
  l.setBlock(base.offset(0,1,2),Blocks.SNOW_BLOCK.defaultBlockState(),3);
  l.setBlock(base.offset(0,2,2),Blocks.SNOW_BLOCK.defaultBlockState(),3);
  BlockState portal=SnowyBlocks.FROST_PORTAL.defaultBlockState().setValue(SnowyPortalBlock.AXIS,Direction.Axis.X);
  for(int y=1;y<=2;y++)for(int w=0;w<=1;w++)l.setBlock(base.offset(0,y,w),portal,3);
 }
 private record Frame(BlockPos base,Direction.Axis axis){}
}
