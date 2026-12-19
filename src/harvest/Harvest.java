package harvest;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.event.player.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.util.Unit;
import net.minecraft.world.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.gamerules.GameRules;
import java.nio.file.*;
import java.util.*;
import static harvest.Farm.*;

public class Harvest implements ModInitializer {
 record Request(int n) implements CustomPacketPayload{
  static final Type<Request> ID=new Type<>(Identifier.parse("harvest:request_v4"));
  public Type<Request> type(){return ID;}
 }
 record Update(String data) implements CustomPacketPayload{
  static final Type<Update> ID=new Type<>(Identifier.parse("harvest:journal_v4"));
  public Type<Update> type(){return ID;}
 }
 Farm farm;
 static volatile boolean clientActive;
 private Path path;
 private boolean dirty;
 private final Map<UUID,Integer> cooldown=new HashMap<>();
 private final Map<UUID,Integer> waiting=new HashMap<>();
 private boolean sweeping;
 private ServerBossEvent timer;
 void updateTimer(MinecraftServer s){
  var e=farm.season;
  if(e.event<0){if(timer!=null)timer.removeAllPlayers();timer=null;return;}
  Component line=Component.literal(Season.EVENTS[e.event]+"   "+Season.time(e.remaining));
  if(timer==null)timer=new ServerBossEvent(UUID.randomUUID(),line,BossEvent.BossBarColor.YELLOW,BossEvent.BossBarOverlay.PROGRESS);
  timer.setName(line);timer.setProgress(e.remaining/600f);
  var players=s.getPlayerList().getPlayers();
  for(var old:List.copyOf(timer.getPlayers()))if(!players.contains(old))timer.removePlayer(old);
  for(var player:players)if(!timer.getPlayers().contains(player))timer.addPlayer(player);
 }
 void reward(ServerPlayer p,int count){
  Member m=me(p);int before=m.level(m.wheat);long drops=m.foundGear;
  long[] prev=m.found.clone();long bonus=m.harvest(count,java.util.concurrent.ThreadLocalRandom.current(),farm.season.event==1);dirty=true;
  for(int i=0;i<5;i++){
   long amount=m.found[i]-prev[i];
   while(amount>0){int n=(int)Math.min(64,amount);give(p,new ItemStack(Grains.ITEMS[i],n));amount-=n;}
  }
  for(int i=4;i>=0;i--)if(m.found[i]>prev[i]){
   String message="§6"+Progress.MUT[i]+" wheat ×"+(m.found[i]-prev[i])+"  •  Sell or trade";
   if(i>=3)p.level().getServer().getPlayerList().broadcastSystemMessage(Component.literal(p.getName().getString()+" found "+message),false);
   else p.sendSystemMessage(Component.literal(message));
   break;
  }
  if(m.foundGear>drops)p.sendSystemMessage(Component.literal("§bGear drop! H > Gear to view equipment and salvage."));
  if(m.level(m.wheat)>before)p.sendSystemMessage(Component.literal("§aFarming level "+m.level(m.wheat)+"! Open Skills."));
 }
 public void onInitialize(){
  Grains.init();
  PlayerBlockBreakEvents.AFTER.register((level,player,pos,state,entity)->{
   if(!sweeping&&player instanceof ServerPlayer p&&p.gameMode()==GameType.SURVIVAL&&state.getBlock()==Blocks.WHEAT&&((CropBlock)Blocks.WHEAT).isMaxAge(state))reward(p,1);
  });
  PayloadTypeRegistry.serverboundPlay().register(Request.ID,StreamCodec.composite(ByteBufCodecs.VAR_INT,Request::n,Request::new));
  PayloadTypeRegistry.clientboundPlay().register(Update.ID,StreamCodec.composite(ByteBufCodecs.STRING_UTF8,Update::data,Update::new));
  ServerLifecycleEvents.SERVER_STARTED.register(s->{
   path=s.getWorldPath(LevelResource.ROOT).resolve("harvest.json");
   timer=null;farm=Farm.load(path);dirty=true;cooldown.clear();waiting.clear();save();rules(s);
   if(farm.endlessDay){
    var rules=s.overworld().getGameRules();
    rules.set(GameRules.ADVANCE_TIME,false,s);rules.set(GameRules.ADVANCE_WEATHER,false,s);
    s.getCommands().performPrefixedCommand(s.createCommandSourceStack(),"time set day");
   }
   System.out.println("[Harvest] Wheat Kings ready: "+path);
  });
  ServerLifecycleEvents.SERVER_STOPPING.register(s->save());
  ServerPlayConnectionEvents.JOIN.register((h,sender,s)->waiting.put(h.getPlayer().getUUID(),s.getTickCount()+200));
  ServerPlayNetworking.registerGlobalReceiver(Request.ID,(packet,c)->{
   ServerPlayer p=c.player();
   if(!ServerPlayNetworking.canSend(p,Update.ID)||farm==null)return;
   if(packet.n()==0)return;
   if(!allow(p,5))return;
   String result=claim(p,packet.n());sync(p,result);
  });
  ServerTickEvents.END_SERVER_TICK.register(this::tick);
  UseItemCallback.EVENT.register((player,level,hand)->{
   if((level.isClientSide()&&!clientActive)||hand!=InteractionHand.MAIN_HAND)return InteractionResult.PASS;
   ItemStack stack=player.getItemInHand(hand);int i=token(stack);
   if(Grains.index(stack)<0&&stack.getItem()!=Items.WHEAT&&(i<0||i>9))return InteractionResult.PASS;
   if(player instanceof ServerPlayer p){
    if(!ServerPlayNetworking.canSend(p,Update.ID))return InteractionResult.PASS;
    if(allow(p,3))use(p,stack,i);
   }else if(!level.isClientSide())return InteractionResult.PASS;
   return InteractionResult.SUCCESS;
  });
  UseBlockCallback.EVENT.register((player,level,hand,hit)->{
   if((level.isClientSide()&&!clientActive)||hand!=InteractionHand.MAIN_HAND)return InteractionResult.PASS;
   int i=token(player.getMainHandItem());BlockPos b=hit.getBlockPos();
   if(!((i==11&&level.getBlockState(b).getBlock()==Blocks.FARMLAND)||(i==10&&level.getBlockState(b).getBlock()==Blocks.WHEAT)))return InteractionResult.PASS;
   if(player instanceof ServerPlayer p&&allow(p,4)&&ServerPlayNetworking.canSend(p,Update.ID))field(p,b,i);
   return InteractionResult.SUCCESS;
  });
 }
 void rules(MinecraftServer s){
  if(farm.globalTicks)s.overworld().getGameRules().set(GameRules.RANDOM_TICK_SPEED,SPEED[farm.speed],s);
 }
 void save(){
  if(!dirty||farm==null)return;
  try{farm.save(path);dirty=false;}catch(Exception ex){System.err.println("[Harvest] Save failed: "+ex);}
 }
 Member me(ServerPlayer p){return farm.member(p.getUUID().toString(),p.getGameProfile().name());}
 boolean allow(ServerPlayer p,int delay){
  if(p.gameMode()!=GameType.SURVIVAL||!p.isAlive())return false;
  int now=p.level().getServer().getTickCount();
  if(now<cooldown.getOrDefault(p.getUUID(),-1))return false;
  cooldown.put(p.getUUID(),now+delay);return true;
 }
 void sync(ServerPlayer p,String note){
  if(ServerPlayNetworking.canSend(p,Update.ID))ServerPlayNetworking.send(p,new Update(JSON.toJson(farm.view(me(p),note))));
 }
 void tick(MinecraftServer s){
  if(farm==null)return;
  int now=s.getTickCount();if(now%20==0&&!s.getPlayerList().getPlayers().isEmpty()){
   int old=farm.season.event;farm.season.second(farm.members);updateTimer(s);dirty=true;
   if(old!=farm.season.event)s.getPlayerList().broadcastSystemMessage(Component.literal(old<0?"Harvest • "+Season.EVENTS[farm.season.event]+" begins!":"Harvest event ended."),false);
   save();
  }
  for(ServerPlayer p:s.getPlayerList().getPlayers()){
   if(waiting.containsKey(p.getUUID())){
    if(ServerPlayNetworking.canSend(p,Update.ID)){
     waiting.remove(p.getUUID());sync(p,"");
     p.sendSystemMessage(Component.literal("§6Harvest §7• Press H for your field journal. Play in Survival."));
    }else if(now>=waiting.get(p.getUUID())){
     waiting.remove(p.getUUID());p.connection.disconnect(Component.literal("Install Harvest 1.9.0 and Fabric API for 26.4 to join."));
    }
    continue;
   }
   if(now%20==0&&p.gameMode()==GameType.SURVIVAL){
    Member m=me(p);m.account.roll(Season.today());farm.production(m);
    if(farm.season.event==5)growEvent(p);
    for(ItemStack a:p.getInventory().getNonEquipmentItems())if(!a.isEmpty()&&a.get(DataComponents.LORE)==null)Grains.describe(a,token(a));
   }
   if(now%40==0){
    sync(p,"");
    p.sendOverlayMessage(Component.literal((farm.crowns==4?"§6KING  ":"")+"§e"+fmt(farm.bank)+" shared   §b"+fmt(me(p).coins)+" coins   §f×"+VALUE[farm.val]+"   §aGrowth "+farm.speed+"/3   §7[H]"));
   }
   if(farm.speed>0&&!farm.globalTicks&&p.gameMode()==GameType.SURVIVAL&&now%4==0)grow(p);
  }
 }
 // Sample only nearby wheat. A vanilla random tick draws from 4096 positions.
 void growEvent(ServerPlayer p){
  var l=p.level();var rng=l.getRandom();
  for(int i=0;i<60;i++){
   var b=p.blockPosition().offset(rng.nextInt(15)-7,0,rng.nextInt(15)-7);
   if(l.hasChunkAt(b)&&l.getBlockState(b).getBlock()==Blocks.WHEAT)((CropBlock)Blocks.WHEAT).growCrops(l,b,l.getBlockState(b));
  }
 }
 void grow(ServerPlayer p){
  ServerLevel l=p.level();BlockPos b=p.blockPosition();var r=l.getRandom();
  int samples=switch(farm.speed){case 1->20;case 2->85;default->256;};
  for(int i=0;i<samples;i++){
   BlockPos a=b.offset(r.nextInt(17)-8,r.nextInt(3)-1,r.nextInt(17)-8);
   if(!l.hasChunkAt(a))continue;
   var state=l.getBlockState(a);
   if(state.getBlock()==Blocks.WHEAT&&state.isRandomlyTicking()){
    state.randomTick(l,a,r);
    if(farm.speed==3)for(int j=0;j<8;j++){
     var again=l.getBlockState(a);if(again.getBlock()!=Blocks.WHEAT||!again.isRandomlyTicking())break;
     again.randomTick(l,a,r);
    }
   }
  }
 }
 static int token(ItemStack stack){
  var d=stack.get(DataComponents.CUSTOM_DATA);return d==null?-1:d.copyTag().getIntOr("harvest_token",-1);
 }
 static ItemStack icon(int i){
  ItemStack a=new ItemStack(i==10?Items.NETHERITE_HOE:i==11?Items.BLAZE_ROD:Items.PAPER);
  CompoundTag d=new CompoundTag();d.putInt("harvest_token",i);
  a.set(DataComponents.CUSTOM_DATA,CustomData.of(d));
  a.set(DataComponents.CUSTOM_NAME,Component.literal("§6"+(i==10?"Reaper":i==11?"Sowing Wand":label(i))));
  if(i==10)a.set(DataComponents.UNBREAKABLE,Unit.INSTANCE);
  if(i<10)a.set(DataComponents.ITEM_MODEL,Identifier.parse("harvest:"+(i<6?"val_up_"+(i+1):i<9?"spd_up_"+(i-5):"wheat_king")));
  Grains.describe(a,i);return a;
 }
 void give(ServerPlayer p,ItemStack a){p.addItem(a);if(!a.isEmpty())p.spawnAtLocation(p.level(),a);}
 ItemStack[] goods(int i){
  return switch(i){
   case 0->new ItemStack[]{new ItemStack(Items.STONE_HOE),new ItemStack(Items.WHEAT_SEEDS,12),new ItemStack(Items.BONE_MEAL,4)};
   case 1->new ItemStack[]{icon(11),new ItemStack(Items.WHEAT_SEEDS,32)};
   case 2->new ItemStack[]{icon(10),new ItemStack(Items.BONE_MEAL,16)};
   case 3->new ItemStack[]{icon(10),icon(11),new ItemStack(Items.WATER_BUCKET),new ItemStack(Items.WHEAT_SEEDS,64),new ItemStack(Items.BONE_MEAL,64)};
   case 4->new ItemStack[]{new ItemStack(Items.WHEAT_SEEDS,16)};
   case 5->new ItemStack[]{new ItemStack(Items.BONE_MEAL,8)};
   case 6->new ItemStack[]{new ItemStack(Items.WATER_BUCKET)};
   case 7->new ItemStack[]{new ItemStack(Items.DIAMOND)};
   default->new ItemStack[0];
  };
 }
 String claim(ServerPlayer p,int action){
  Member m=me(p);
  if(action>=200){
   dirty=true;
   if(action>=1000)return farm.season.trade(farm.members,p.getUUID().toString(),action);
   if(action>=240&&action<245){
    int i=action-240;ItemStack a=p.getMainHandItem();
    if(Grains.index(a)!=i)return "Hold that mutation in your main hand.";
    m.account.stock[i]+=a.getCount();a.shrink(a.getCount());return "Stack moved to vault.";
   }
   if(action>=250&&action<255){
    int i=action-250;
    if(m.account.stock[i]<1||p.getInventory().getNonEquipmentItems().stream().noneMatch(ItemStack::isEmpty))return "Need stock and a free slot.";
    int n=(int)Math.min(64,m.account.stock[i]);m.account.stock[i]-=n;give(p,new ItemStack(Grains.ITEMS[i],n));return "Withdrew "+n+" wheat.";
   }
   return farm.extra(m,action);
  }
  if(action>=60&&action<=83){dirty=true;return m.action(action);}
  if(action==41&&farm.crowns>=3)return "Bulk banking is already unlocked.";
  if(action>=30&&action<42){
   int i=action-30,cost=m.price(i);
   if(cost<0)return "Already maxed.";
   if(m.coins<cost)return "Need "+fmt(cost-m.coins)+" more coins.";
   var stacks=goods(i);
   if(p.getInventory().getNonEquipmentItems().stream().filter(ItemStack::isEmpty).count()<stacks.length)return "Free "+stacks.length+" inventory slots first.";
   if(!m.pay(i))return "Purchase declined.";
   dirty=true;
   for(var a:stacks)give(p,a);
   return GOODS[i]+" purchased for "+fmt(cost)+" coins.";
  }
  if(action>=50&&action<54){
   int amount=m.reward(action-50);
   if(amount==0)return "Challenge not ready.";
   dirty=true;return "Challenge complete! +"+fmt(amount)+" coins";
  }
  if(action==5&&(farm.crowns>=3||m.perks[3]>0)){
   int count=0;
   for(ItemStack a:p.getInventory().getNonEquipmentItems())if(a.getItem()==Items.WHEAT){
    count+=a.getCount();a.shrink(a.getCount());
   }
   if(count==0)return "No wheat in your inventory.";
   dirty=true;return "+"+fmt(farm.deposit(m,count))+" credits from "+count+" wheat";
  }
  if(action==4){
   if(!farm.rank(m))return "Harvest more wheat to earn this rank.";
   dirty=true;return "Rank "+m.rank+" earned. +"+10*m.rank+"% on deposits.";
  }
  if(action>=10&&action<=19){
   int i=action-10;
   if(i<9&&farm.owned(i))return "Already active.";
   give(p,icon(i));return "Token issued. Right-click it in the air.";
  }
  return "Unknown action.";
 }
 void use(ServerPlayer p,ItemStack a,int i){
  Member m=me(p);MinecraftServer s=p.level().getServer();String msg;

  int strain=Grains.index(a);
  if(strain>=0){
   long sale=(Progress.BONUS[strain]*(100+m.skills[4]*30)/100)*a.getCount();
   m.coins+=sale;a.shrink(a.getCount());msg="Mutation sale +"+sale+" coins";p.sendSystemMessage(Component.literal(msg));
  }else if(a.getItem()==Items.WHEAT){
   long before=m.coins;long gain=farm.deposit(m,a.getCount());a.shrink(a.getCount());
   msg="+"+fmt(gain)+" shared  •  +"+fmt(m.coins-before)+" coins";p.sendOverlayMessage(Component.literal("§e"+msg));
  }else{
   if(i==9){
    if(!farm.crown()){p.sendSystemMessage(Component.literal(farm.crowns==4?"All crowns earned!":"Reach "+fmt(farm.goal())+" unspent credits first."));return;}
    msg="Wheat King  •  "+fmt(GOALS[farm.crowns-1]);
    for(ServerPlayer q:s.getPlayerList().getPlayers())q.connection.send(new ClientboundSetTitleTextPacket(Component.literal("§6"+msg)));
   }else{
    String err=farm.buy(i);if(err!=null){p.sendSystemMessage(Component.literal(err));return;}
    if(i>=6)rules(s);msg=label(i)+" unlocked";
   }
   a.shrink(1);
   s.getPlayerList().broadcastSystemMessage(Component.literal("§6"+p.getName().getString()+"  •  "+msg),false);
   p.level().playSound(null,p.blockPosition(),net.minecraft.sounds.SoundEvents.PLAYER_LEVELUP,net.minecraft.sounds.SoundSource.PLAYERS,1,1);
  }
  dirty=true;sync(p,msg);
 }
 void field(ServerPlayer p,BlockPos base,int tool){
  ServerLevel l=p.level();ItemStack seed=p.getOffhandItem();int n=0;
  if(tool==11&&seed.getItem()!=Items.WHEAT_SEEDS){p.sendSystemMessage(Component.literal("Put wheat seeds in your offhand."));return;}
  Member m=me(p);int reach=m.perks[1];
  int radius=(farm.crowns>=2?7:4)+reach,limit=(farm.crowns>=2?192:64)+32*reach;
  if(tool==10){limit+=m.capacity();radius=Math.max(radius,(int)Math.ceil((Math.sqrt(limit)-1)/2));}
  for(int r=0;r<=radius&&n<limit;r++)for(int x=-r;x<=r&&n<limit;x++)for(int z=-r;z<=r&&n<limit;z++){
   if(Math.max(Math.abs(x),Math.abs(z))!=r)continue;
   BlockPos b=base.offset(x,0,z);
   if(!l.hasChunkAt(b)||!l.mayInteract(p,b)||!l.getWorldBorder().isWithinBounds(b))continue;
   var state=l.getBlockState(b);
   if(tool==10&&state.getBlock()==Blocks.WHEAT&&((CropBlock)Blocks.WHEAT).isMaxAge(state)){
    boolean broken;sweeping=true;try{broken=p.gameMode.destroyBlock(b);}finally{sweeping=false;}
    if(broken){
     n++;
     if(farm.crowns>=1&&seed.getItem()==Items.WHEAT_SEEDS&&!seed.isEmpty()
       &&l.getBlockState(b).isAir()&&l.getBlockState(b.below()).getBlock()==Blocks.FARMLAND
       &&l.setBlockAndUpdate(b,Blocks.WHEAT.defaultBlockState()))seed.shrink(1);
    }
   }else if(tool==11&&!seed.isEmpty()&&state.getBlock()==Blocks.FARMLAND&&l.getBlockState(b.above()).isAir()&&l.mayInteract(p,b.above())){
    if(l.setBlockAndUpdate(b.above(),Blocks.WHEAT.defaultBlockState())){seed.shrink(1);n++;}
   }
  }
  if(n>0){dirty=true;if(tool==10){m.reaped+=n;reward(p,n);}else m.planted+=n;}
  p.sendOverlayMessage(Component.literal((tool==10?"Harvested ":"Planted ")+n+" wheat"));
 }
}
