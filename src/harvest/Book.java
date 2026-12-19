package harvest;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.*;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.resources.Identifier;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import java.util.*;
import static harvest.Farm.*;
import static harvest.Progress.*;
import static harvest.Season.*;

public final class Book implements ClientModInitializer {
 static View view;
 static boolean requested,announced;
 static String note="";
 static long until;
 static void toast(String s){note=s;until=System.currentTimeMillis()+3500;}
 public void onInitializeClient(){
  var category=KeyMapping.Category.register(Identifier.parse("harvest:journal"));
  var key=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.harvest.journal",InputConstants.KEY_H,category));
  ClientCommandRegistrationCallback.EVENT.register((dispatcher,ctx)->dispatcher.register(
    ClientCommands.literal("harvest").executes(cmd->{requested=true;return 1;})));
  System.out.println("[Harvest] Client 1.9.0 ready: H or /harvest");
  ClientPlayConnectionEvents.DISCONNECT.register((c,m)->{requested=announced=false;view=null;until=0;Harvest.clientActive=false;});
  ClientPlayNetworking.registerGlobalReceiver(Harvest.Update.ID,(msg,ctx)->{
   Harvest.clientActive=true;view=JSON.fromJson(msg.data(),View.class);
   if(!view.note().isEmpty())toast(view.note());
  });
  ClientTickEvents.END_CLIENT_TICK.register(mc->{
   while(key.consumeClick()) if(mc.gui.screen()==null)requested=true;
   if(mc.player==null)return;
   if(view!=null&&!announced){
    announced=true;
    mc.player.sendSystemMessage(Component.literal("Harvest 1.9.0 • Journal: "+key.getTranslatedKeyMessage().getString()+" or /harvest"));
   }
   if(requested&&mc.gui.screen()==null){
    requested=false;
    if(view==null){mc.player.sendSystemMessage(Component.literal("Harvest: waiting for farm data. Try /harvest again in a few seconds."));return;}
    mc.gui.setScreen(new Journal());
   }
  });
 }
 static final class Journal extends Screen {
  static final String[] tabs={"Kits","Boosts","Ranks","Jobs","Crowns","Map","Learn","Home","Skills","Crops","Gear","Mill","Events","Contracts","Bakery","Market","Vault","Prestige","Colors","Items","Perks","List"};
  static final int[] order={7,6,5,1,2,4,8,10,9,3,12,13,11,14,0,19,20,17,16,21,15,18};
  static final String[] names={"Forest","Midnight","Plum","Ember","Ocean","Graphite"};
  static final int[][] palette={
   {0xff101e1d,0xff162c29,0xff234039,0xff34584b,0xffffd477},
   {0xff101425,0xff192038,0xff293455,0xff394a72,0xff90bbff},
   {0xff211426,0xff321e3d,0xff493058,0xff664377,0xffffb6fa},
   {0xff251713,0xff35201b,0xff55342a,0xff704636,0xffffae76},
   {0xff091e29,0xff103344,0xff1a4958,0xff256472,0xff73f6eb},
   {0xff151519,0xff232328,0xff35353e,0xff484954,0xffebef92}};
  int INK,BASE,CARD,HOT,GOLD;
  static final int EDGE=0xff53646b,LEAF=0xffa8e5a2,CREAM=0xfff9f2dc,FOG=0xffc1cbd2;
  float zoom=1; int mx,my,help,kind,mode,price=5,market,pending;
  String question="";
  void send(int n){
   if(ClientPlayNetworking.canSend(Harvest.Request.ID))ClientPlayNetworking.send(new Harvest.Request(n));
   else toast("Disconnected. Rejoin the server.");
  }
  void ask(int n,String q){pending=n;question=q;hits.clear();}
  final ItemStack[] strains=new ItemStack[5];
  final ItemStack[] icons=new ItemStack[12];
  record Hit(int x,int y,int w,int h,int code){
   boolean clicked(MouseButtonEvent event,float scale){return event.isLeftMouse() && in(event.x()/scale,event.y()/scale);}
   boolean in(double a,double b){return a>=x&&b>=y&&a<x+w&&b<y+h;}
  }
  int page=7,x,y,section=0;
  String tip;
  GuiGraphicsExtractor g;
  List<Hit> hits=new ArrayList<>();
  Journal(){
   super(Component.literal("Harvest journal"));
   for(int i=0;i<5;i++){
    strains[i]=new ItemStack(Grains.ITEMS[i]);
   }
   for(int i=0;i<icons.length;i++)icons[i]=Harvest.icon(i);
  }
  public boolean isPauseScreen(){return false;}
  void box(int a,int b,int w,int h,int c){g.fill(x+a,y+b,x+a+w,y+b+h,c);}
  void text(int a,int b,String s,int col){g.text(font,s,x+a,y+b,col,false);}
  void center(int a,int b,int w,String s,int col){
   s=font.plainSubstrByWidth(s,w-4);text(a+(w-font.width(s))/2,b,s,col);
  }
  void bar(int a,int b,int w,long n,long max){
   box(a,b,w,4,INK);box(a,b,(int)(w*Math.min(1,(double)n/max)),4,n>=max?LEAF:GOLD);
  }
  void button(int a,int b,int w,int h,String t,int code,ItemStack icon,int color){
   Hit hit=new Hit(x+a,y+b,w,h,code);
   boolean hover=code!=0&&hit.in(mx,my);
   if(code!=0)hits.add(hit);
   box(a,b,w,h,hover?HOT:code==0?INK:CARD);
   box(a,b+h-2,w,2,hover?GOLD:code==0?BASE:EDGE);
   if(icon!=null){g.item(icon,x+a+4,y+b+(h-16)/2);a+=22;w-=22;}
   center(a,b+(h-8)/2,w,t,hover?CREAM:color);
  }
  void node(int a,int b,int code,ItemStack icon,String info,boolean won){
   Hit hit=new Hit(x+a,y+b,24,24,code);
   if(code!=0)hits.add(hit);
   boolean over=hit.in(mx,my);
   if(over)tip=info;
   box(a,b,24,24,over?GOLD:won?LEAF:code==0?EDGE:FOG);
   box(a+1,b+1,22,22,over?HOT:won?CARD:INK);
   g.item(icon,x+a+4,y+b+4);
  }
  @Override public boolean mouseClicked(MouseButtonEvent e,boolean twice){
   if(!e.isLeftMouse())return false;
   for(Hit h:hits)if(h.clicked(e,zoom)){
    int code=h.code();
    if(code==-500){send(pending);pending=0;}
    else if(code==-501)pending=0;
    else if(code==-19)onClose();
    else if(code==-40||code==-41)help=Math.floorMod(help+(code==-40?-1:1),Handbook.PAGES.length);
    else if(code==-42)market=Math.max(0,market-1);
    else if(code==-43)market++;
    else if(code==-44)kind=(kind+1)%5;
    else if(code==-45)mode=(mode+1)%3;
    else if(code==-46||code==-47)price=Math.clamp(price+(code==-46?-1:1),1,99);
    else if(code==-48||code==-49)price=Math.clamp(price+(code==-48?-10:10),1,99);
    else if(code<=-100){page=-code-100;market=0;}
    else if(code<=-20){page=code==-20?0:code==-21?19:20;}
    else if(code<0)page=-code-1;
    else if(code==72)ask(72,"Refund all skills for 100 personal coins?");
    else if(code==230)ask(230,"Reset level, skills, mill and oven for prestige?");
    else if(code>=10000){
     for(var o:view.board().offers())if(o.id()==code)ask(code,(o.mine()?"Cancel":o.mode()==2?"Bid on":o.mode()==0?"Buy":"Sell")+" "+MUT[o.item()]+" wheat • "+fmt(o.price())+" coins?");
    }
    else if(code>=1000)ask(code,"Post "+MUT[kind]+" "+new String[]{"sale","buy order","auction"}[mode]+" for "+fmt(price*Math.max(1,BONUS[kind]/5))+"?");
    else send(code);
    hits.clear();return true;
   }
   return super.mouseClicked(e,twice);
  }
  @Override public void extractRenderState(GuiGraphicsExtractor gui){
   g=gui;hits.clear();
   zoom=Math.min(width/446f,height/226f);
   x=Math.round(width/zoom/2)-87;y=Math.round(height/zoom/2)-112;
   mx=(int)(g.mouseX()/zoom);my=(int)(g.mouseY()/zoom);
   int[] theme=palette[view==null?0:view.me().account.theme];
   INK=theme[0];BASE=theme[1];CARD=theme[2];HOT=theme[3];GOLD=theme[4];
   g.fill(0,0,width,height,INK);
   g.pose().pushMatrix();
   try{g.pose().scale(zoom,zoom);draw();}finally{g.pose().popMatrix();}
  }
  void draw(){
   box(-133,1,130,222,BASE);box(0,1,307,222,BASE);
   text(-123,10,"HARVEST",GOLD);text(-49,10,"1.9",FOG);
   for(int i=0;i<order.length;i++){
    int n=order[i],a=-129+(i%2)*62,b=26+i/2*17;
    button(a,b,60,16,tabs[n],-100-n,null,n==page?GOLD:CREAM);
    if(page==n)box(a,b,2,15,GOLD);
   }
   box(2,2,302,31,INK);
   g.item(new ItemStack(Items.WHEAT),x+7,y+9);
   text(29,12,tabs[page],GOLD);button(281,8,19,17,"x",-19,null,FOG);
   View v=view;
   if(v==null){center(0,98,308,"Opening the farm ledger...",CREAM);return;}
   Member m=v.me();var w=m.account;var board=v.board();
   center(82,6,196,"Shared "+fmt(v.bank())+" / "+fmt(v.goal()),CREAM);
   center(82,18,196,"My coins  "+fmt(m.coins),0xff85e5ff);
   bar(9,35,290,v.bank(),v.goal());
   button(9,43,100,19,"Level "+m.level(m.wheat)+"   P"+w.prestige,-8,null,LEAF);
   button(113,43,186,19,(board.event()<0?"Next event":EVENTS[board.event()])+"   "+time(board.remaining()),-113,null,GOLD);
   section=page==19?1:page==20?2:0;
   switch(page){
    case 7->{
     int lv=m.level(m.wheat);long xp=m.xp(m.wheat),base=threshold(lv);
     box(9,68,290,35,INK);text(15,74,"FARMING   "+lv+" / 30",GOLD);
     center(134,74,160,lv==30?"Max level":fmt(xp)+" / "+fmt(threshold(lv+1))+" XP",CREAM);
     bar(15,91,278,lv==30?1:xp-base,lv==30?1:threshold(lv+1)-base);
     button(9,108,142,25,m.points(m.wheat)+" skill points",-9,new ItemStack(Items.EXPERIENCE_BOTTLE),LEAF);
     button(155,108,144,25,m.stars()+"/5 mutations",-10,new ItemStack(Items.AMETHYST_SHARD),LEAF);
     button(9,137,142,25,fmt(m.shards)+" salvage",-11,new ItemStack(Items.ANVIL),CREAM);
     button(155,137,144,25,fmt(m.flour)+" ready",-12,new ItemStack(Items.BREAD),CREAM);
     button(9,168,290,25,m.boost>0?"Surge active  /  "+m.boost+" wheat left":m.charge>=128?"Activate Surge   /   3x coins on 64 wheat":"Surge   /   "+m.charge+" of 128 ripe crops",m.boost==0&&m.charge>=128?75:0,null,GOLD);
     bar(9,193,290,m.charge,128);
    }
    case 8->{
     text(11,72,"Points  "+m.points(m.wheat)+"   /   Level "+m.level(m.wheat),GOLD);
     button(195,67,104,17,"Reset: 100",m.spentPoints()?72:0,null,FOG);
     tip="Spend 2 points in a skill to open the next one.";
     for(int r=0;r<4;r++){
      int b=87+r*28;
      text(10,b+8,PATHS[r],LEAF);box(53,b+11,235,2,EDGE);
      for(int col=0;col<3;col++){
       int i=r*3+col,a=53+col*83;
       boolean open=m.unlocked(i);
       button(a,b,78,23,NODES[i],open&&m.skills[i]<3?60+i:0,null,open?CREAM:FOG);
       for(int k=0;k<3;k++)box(a+3+k*25,b+20,22,3,k<m.skills[i]?GOLD:EDGE);
       if(new Hit(x+a,y+b,78,23,0).in(mx,my))tip=EFFECT[i]+"  /  "+m.skills[i]+"/3"+(open?"":"  locked");
      }
     }
    }
    case 9->{
     tip="Each discovery adds 3% to personal deposits.";
     text(11,71,"WHEAT  /  "+m.stars()+" of 5",GOLD);
     center(122,71,176,"Luck "+m.luck()+"%   /   Coins +"+3*m.stars()+"%",LEAF);
     for(int i=0;i<5;i++){
      int b=85+i*23;
      box(9,b,290,21,INK);box(9,b,2,21,COLORS[i+1]);
      g.item(strains[i],x+15,y+b+2);
      text(36,b+6,MUT[i],COLORS[i+1]);
      center(101,b+6,69,fmt(m.found[i])+" found",FOG);
      center(170,b+6,64,String.format(Locale.ROOT,"%.3f%%",ODDS[i]*m.luck()*(board.event()==1?3:1)/20000.0),CREAM);
      center(234,b+6,63,"+"+fmt(BONUS[i]*(100+30*m.skills[4])/100),GOLD);
      if(new Hit(x+9,y+b,290,21,0).in(mx,my))tip=MUT[i]+" wheat   /   odds per ripe crop and coin bonus";
     }
    }
    case 10->{
     text(10,70,fmt(m.shards)+" salvage",GOLD);
     center(129,70,170,"Drop within "+(160-m.dry)+" crops",FOG);
     Item[] gearIcons={Items.NETHERITE_HOE,Items.LEATHER,Items.RABBIT_FOOT,Items.GRINDSTONE};
     for(int i=0;i<4;i++){
      int b=84+i*29,n=m.gear[i],cost=m.forgePrice(i);
      box(9,b,290,27,INK);g.item(new ItemStack(gearIcons[i]),x+14,y+b+5);
      text(36,b+4,SLOT[i]+"  /  "+RARITY[n],COLORS[n]);
      text(36,b+15,"+"+m.stat(i)+(i==0?"":"%")+" "+STAT[i],FOG);
      button(210,b+3,85,21,cost<0?"Max":"Forge "+cost,cost<0?0:80+i,null,m.shards>=cost?GOLD:FOG);
     }
    }
    case 11->{
     int price=m.millPrice();
     text(11,72,"MILL   /   "+m.mill+" of 12",GOLD);
     center(146,72,152,m.speed()+" grain/s   "+m.output()+"%",LEAF);
     box(9,87,140,44,INK);box(155,87,144,44,INK);
     center(9,95,140,"Grain reserve",FOG);center(9,111,140,fmt(m.grain),CREAM);
     center(155,95,144,"Coins ready",FOG);center(155,111,144,fmt(m.flour),GOLD);
     button(9,137,140,23,price<0?"Max level":(m.mill==0?"Build ":"Upgrade ")+fmt(price),price<0?0:73,null,GOLD);
     button(155,137,144,23,"Collect coins",m.flour>0?74:0,null,LEAF);
     text(11,169,"Deposits also stock the mill, 1 grain per wheat.",FOG);
     text(11,183,"Milled so far   "+fmt(m.milled),CREAM);
    }
    case 5->{
     tip=m.wheat==0?"Right-click wheat in air to earn both currencies.":"Hover a node for details. Click to select.";
     box(9,67,290,130,INK);
     int line=EDGE;
     box(38,136,142,2,line);box(76,94,2,85,line);
     box(125,96,2,84,line);box(125,96,146,2,line);box(125,179,149,2,line);
     for(int a=0;a<3;a++)box(201+35*a,84,2,28,line);
     node(18,125,-7,new ItemStack(Items.BOOK),"Read the field guide",false);
     node(65,125,-20,icons[10],"Shop for farming kits",false);
     node(65,81,-22,new ItemStack(Items.EMERALD),"Personal upgrades",false);
     node(65,166,-21,new ItemStack(Items.WHEAT_SEEDS),"Shop for supplies",false);
     node(166,125,v.crowns()<4?19:0,icons[9],"Crown token at "+fmt(v.goal())+" credits",v.crowns()>0);
     text(202,134,"Crowns "+v.crowns()+"/4",GOLD);
     text(104,81,"Value",GOLD);text(102,164,"Growth",LEAF);
     for(int i=0;i<9;i++){
      boolean won=i<6?v.val()>i:v.speed()>i-6;
      node(190+35*(i%3),i<3?70:i<6?97:167,!won?10+i:0,icons[i],label(i)+(won?"   /   Active":"   /   "+fmt(COST[i])+" credits"),won);
     }
    }
    case 0,19,20->{
     tip="Click a price to spend your coins. Hover for details.";
     String[] categories={"Kits","Items","Upgrades"};
     for(int k=0;k<3;k++)button(9+98*k,68,94,18,categories[k],-20-k,null,k==section?GOLD:FOG);
     Item[] items={Items.STONE_HOE,Items.BLAZE_ROD,Items.NETHERITE_HOE,Items.CHEST,Items.WHEAT_SEEDS,Items.BONE_MEAL,Items.WATER_BUCKET,Items.DIAMOND,Items.GOLD_NUGGET,Items.IRON_HOE,Items.WHEAT,Items.BARREL};
     for(int k=0;k<4;k++){
      int i=4*section+k,b=89+27*k,cost=m.price(i);
      box(9,b,290,25,INK);g.item(new ItemStack(items[i]),x+13,y+b+4);
      text(34,b+3,GOODS[i]+(i>=8?"  "+m.perks[i-8]+"/"+(i==11?1:4):""),CREAM);
      text(34,b+14,font.plainSubstrByWidth(DESC[i],174),FOG);
      boolean max=cost<0||(i==11&&v.crowns()>=3);
      button(211,b+2,85,21,max?"Owned":fmt(cost)+" coins",max?0:30+i,null,m.coins>=cost?LEAF:GOLD);
      if(new Hit(x+9,y+b,290,25,0).in(mx,my))tip=DESC[i];
     }
    }
    case 3->{
     for(int i=0;i<4;i++){
      int b=68+33*i,t=m.jobs[i];boolean done=t>=TARGETS[i].length;
      int goal=done?1:TARGETS[i][t];long n=m.progress(i);
      box(9,b,290,30,INK);text(14,b+4,JOBS[i]+"   "+t+"/8",CREAM);
      text(14,b+15,done?"All tiers cleared":fmt(n)+" / "+fmt(goal),FOG);
      bar(14,b+25,178,n,goal);
      button(199,b+4,96,22,done?"Complete":(n>=goal?"Claim +":"Reward ")+fmt(REWARDS[t]),!done&&n>=goal?50+i:0,null,done?LEAF:GOLD);
     }
    }
    case 1->{
     text(10,70,"VALUE   /   shared credits per wheat",GOLD);
     for(int i=0;i<9;i++){
      boolean done=i<6?v.val()>i:v.speed()>i-6;int a=9+i%3*98,b=i<6?82+i/3*33:163;
      int c=done?LEAF:v.bank()>=COST[i]?GOLD:FOG;
      button(a,b,94,31,"",done?0:10+i,icons[i],c);
      text(a+24,b+5,i<6?"x"+VALUE[i+1]:"Tier "+(i-5),CREAM);
      text(a+24,b+17,done?"Active":fmt(COST[i]),c);
     }
     text(10,151,v.globalTicks()?"GROWTH   /   world ticks":"GROWTH   /   nearby wheat",GOLD);
    }
    case 2->{
     text(10,72,"YOUR HARVEST",GOLD);text(160,72,"TOP 5   /   wheat",GOLD);
     box(9,85,142,110,INK);box(156,85,143,110,INK);
     text(15,92,fmt(m.wheat)+" delivered",CREAM);
     text(15,106,"Shared bonus +"+(10*(m.rank+m.perks[2])+15*m.skills[7])+"%",LEAF);
     if(m.rank<MILES.length){
      int target=MILES[m.rank];text(15,122,"Next: "+fmt(target),FOG);bar(15,136,130,m.wheat,target);
      button(15,147,130,20,"Claim rank "+(m.rank+1),m.wheat>=target?4:0,null,GOLD);
     }else text(15,130,"Master farmer",GOLD);
     text(15,177,font.plainSubstrByWidth(fmt(m.earned)+" credits",130),FOG);
     for(int i=0;i<v.top().length;i++)text(162,92+i*17,font.plainSubstrByWidth(v.top()[i],132),i==0?GOLD:CREAM);
     text(162,179,font.plainSubstrByWidth("Total: "+fmt(v.earned()),132),LEAF);
    }
    case 4->{
     text(10,71,"CROWN REWARDS   /   permanent, shared",GOLD);
     String[] rewards={"Replant with offhand seeds","Reap up to 192 crops","Bank all carried wheat","Wheat King HUD title"};
     for(int i=0;i<4;i++){
      int b=85+20*i;box(9,b,290,18,i<v.crowns()?CARD:INK);
      text(14,b+5,new String[]{"1M","10M","100M","1B"}[i],i<v.crowns()?LEAF:GOLD);
      text(54,b+5,rewards[i],CREAM);text(260,b+5,i<v.crowns()?"Won":i==v.crowns()?"Next":"-",FOG);
     }
     bar(9,166,290,v.bank(),v.goal());
     button(9,171,141,24,"Crown token",v.crowns()<4?19:0,icons[9],GOLD);
     button(155,171,144,24,"Bank ALL wheat",(v.crowns()>=3||m.perks[3]>0)?5:0,new ItemStack(Items.WHEAT),LEAF);
    }
    case 6->{
     String[] lines=Handbook.PAGES[help];
     button(9,67,30,19,"<",-40,null,GOLD);button(269,67,30,19,">",-41,null,GOLD);
     center(42,72,224,(help+1)+"/"+Handbook.PAGES.length+"    "+lines[0],GOLD);
     for(int i=1;i<lines.length;i++)text(12,80+i*13,font.plainSubstrByWidth(lines[i],285),i%2==1?CREAM:FOG);
    }
    case 12->{
     int e=board.event();center(8,77,292,e<0?"Next event in "+time(board.remaining()):EVENTS[e]+"   "+time(board.remaining()),GOLD);
     for(int i=0;i<7;i++){
      int b=94+i*15;if(i==e)box(8,b-3,292,14,HOT);
      text(12,b,EVENTS[i],i==e?GOLD:FOG);
      if(i==6&&e==6)button(138,b-4,153,15,"5 salvage / 120 coins",214,null,GOLD);
      else text(131,b,EFFECTS[i],CREAM);
     }
    }
    case 13->{
     for(int i=0;i<4;i++){
      int b=68+33*i;box(9,b,290,30,INK);
      text(14,b+4,(i<2?"Daily":"Weekly")+"   "+TASK[i]+" wheat",CREAM);
      text(14,b+15,fmt(w.done[i])+" / "+fmt(CONTRACT[i]),FOG);
      bar(14,b+25,178,w.done[i],CONTRACT[i]);
      button(199,b+4,96,22,w.claimed[i]?"Claimed":"+"+fmt(PAY[i]*(board.event()==4?2:1))+" coins",!w.claimed[i]&&w.done[i]>=CONTRACT[i]?210+i:0,null,GOLD);
     }
    }
    case 14->{
     text(11,74,"OVEN    "+w.oven+" / 8",GOLD);text(160,74,(w.oven==0?0:1<<(w.oven-1))+" batches / second",LEAF);
     String[] stage={"Flour","Dough","Bread"};long[] stock={m.flour,w.dough,w.bread};
     for(int i=0;i<3;i++){int a=9+i*98;box(a,89,94,39,INK);center(a,95,94,stage[i],FOG);center(a,111,94,fmt(stock[i]),CREAM);}
     button(9,135,142,23,w.oven==8?"Max oven":"Oven +1   "+fmt(w.ovenCost()),w.oven<8?220:0,null,GOLD);
     button(155,135,144,23,w.auto?"Pause line":"Start line",w.oven>0?221:0,null,LEAF);
     button(9,166,290,25,"Sell all bread   +"+fmt(w.bread*12)+" coins",w.bread>0?222:0,null,GOLD);
    }
    case 15->{
     var offers=board.offers();market=Math.min(market,Math.max(0,(offers.length-1)/4));
     button(9,68,28,18,"<",-42,null,FOG);button(271,68,28,18,">",-43,null,FOG);
     center(40,73,228,"Order book    "+(market+1)+" / "+Math.max(1,(offers.length+3)/4),GOLD);
     if(offers.length==0)center(9,132,290,"No orders. Store wheat in Vault, then open List.",FOG);
     for(int j=0;j<4&&4*market+j<offers.length;j++){
      var o=offers[4*market+j];int b=89+j*27;
      box(9,b,290,25,INK);g.item(strains[o.item()],x+12,y+b+4);
      text(36,b+3,MUT[o.item()]+"   "+o.owner(),CREAM);
      text(36,b+14,new String[]{"Sale","Wanted","Auction"}[o.mode()]+"   "+time(o.left()),FOG);
      button(184,b+2,111,21,o.mine()?"Cancel":o.leading()?"Leading":new String[]{"Buy ","Sell ","Bid "}[o.mode()]+fmt(o.price()),o.leading()?0:o.id(),null,GOLD);
     }
    }
    case 16->{
     for(int i=0;i<5;i++){
      int b=68+i*26;box(9,b,290,24,INK);g.item(strains[i],x+12,y+b+4);
      text(34,b+8,MUT[i]+"   "+fmt(w.stock[i]),CREAM);
      button(156,b+2,64,20,"Store",240+i,null,LEAF);button(223,b+2,73,20,"Withdraw",w.stock[i]>0?250+i:0,null,GOLD);
     }
    }
    case 17->{
     int n=w.prestige;boolean max=n==7;
     text(11,72,"PRESTIGE   "+n+" / 7",GOLD);text(149,72,"+"+(n*25)+"% deposit coins",LEAF);
     center(9,93,290,max?"Final tier complete":fmt(w.cycle)+" / "+fmt(PRESTIGE[n])+" wheat",CREAM);
     bar(9,107,290,max?1:w.cycle,max?1:PRESTIGE[n]);
     text(11,121,"Resets level, skills, mill and oven levels.",GOLD);
     text(11,136,"Keep your wallet, gear, stock, ranks and perks.",CREAM);
     text(11,151,"Your new delivery counter starts at zero.",FOG);
     button(9,170,290,24,max?"Complete":"Prestige   /   +25% delivery coins",!max&&w.cycle>=PRESTIGE[n]?230:0,null,GOLD);
    }
    case 18->{
     for(int i=0;i<6;i++){
      int a=9+i%2*147,b=69+i/2*43;
      button(a,b,143,39,names[i]+(i==w.theme?" *":""),200+i,null,palette[i][4]);
      for(int j=0;j<5;j++)box(a+6+j*26,b+29,26,5,palette[i][j]);
     }
    }
    case 21->{
     button(9,68,142,25,MUT[kind],-44,strains[kind],CREAM);
     button(155,68,144,25,new String[]{"Sell","Buy order","Auction"}[mode],-45,null,GOLD);
     text(11,102,"Vault: "+fmt(w.stock[kind]),FOG);center(90,102,208,"Sales: "+fmt(board.older()[kind])+" > "+fmt(board.prior()[kind])+" > "+fmt(board.last()[kind]),FOG);
     int cost=price*Math.max(1,BONUS[kind]/5);
     for(int j=0;j<4;j++)button(9+j*74,117,68,20,new String[]{"-10","-1","+1","+10"}[j],new int[]{-48,-46,-47,-49}[j],null,CREAM);
     center(9,147,290,(mode==2?"Opening bid   ":"Unit price   ")+fmt(cost)+" coins",GOLD);
     button(9,168,290,25,"Post one "+MUT[kind]+" wheat",1000+mode*1000+kind*100+price,null,LEAF);
    }
   }
   box(2,201,304,21,INK);
   String hint=switch(page){case 0,19,20,5,8,9->tip;
    case 6->"Use the arrows to browse all 15 lessons.";
    case 12->"Events last 10 minutes. Empty servers pause.";
    case 13->"Resets at 00:00 UTC. Weekly resets on Monday.";
    case 14->"4 flour > 1 dough > 1 bread. Runs in Survival.";
    case 15->"One item per order. Your purchases go to Vault.";
    case 16->"To store, hold a rare wheat stack in your hand.";
    case 17->"Personal reset only. Your shared bank stays.";
    case 18->"Your colors are saved for this server.";
    case 21->"Click variety or order type to cycle options.";case 7->"Break ripe wheat for drops. Deposit in air for XP.";case 10->"Best roll equips. Extras become salvage.";case 11->"The mill runs while you are online in Survival.";case 4->"Use the token at your goal. Keep your balance.";case 1->"Click for a free token. Use it to spend credits.";case 2->"Ranks count real wheat, before multipliers.";case 3->"Claim each tier once. Rewards go to your wallet.";default->"Map opens the quest tree. Esc closes the book.";};
   center(3,208,302,System.currentTimeMillis()<until?note:hint,System.currentTimeMillis()<until?GOLD:FOG);
   if(pending!=0){
    hits.clear();box(-133,1,440,222,0xcc000000);box(1,75,305,75,EDGE);box(2,76,303,73,BASE);
    center(3,90,300,question,GOLD);
    button(14,111,132,25,"Cancel",-501,null,CREAM);
    button(159,111,132,25,"Confirm",-500,null,GOLD);
   }
  }
 }
}
