package harvest;
import java.util.*;
import java.util.stream.*;
import com.google.gson.Gson;
import java.nio.file.*;
import java.io.*;

final class Farm {
 Season season=new Season();
 String extra(Member m,int a){
  var w=m.account;w.roll(Season.today());
  if(a>=200&&a<206){w.theme=a-200;return "Theme saved.";}
  if(a>=210&&a<=213){
   int i=a-210;if(w.claimed[i]||w.done[i]<Season.CONTRACT[i])return "Contract unavailable.";
   int payout=Season.PAY[i]*(season.event==4?2:1);
   w.claimed[i]=true;m.coins+=payout;return "+"+payout+" contract coins";
  }
  if(a==214&&season.event==6&&m.coins>=120){m.coins-=120;m.shards+=5;return "Bought 5 salvage.";}
  if(a==220){
   int cost=w.ovenCost();if(cost<0||m.coins<cost)return "Upgrade unavailable.";
   m.coins-=cost;m.spent+=cost;w.oven++;return "Oven level "+w.oven;
  }
  if(a==221&&w.oven>0){w.auto=!w.auto;return w.auto?"Bread line running":"Bread line paused";}
  if(a==222&&w.bread>0){long n=w.bread*12;m.coins+=n;w.bread=0;return "+"+fmt(n)+" bakery coins";}
  if(a==230){
   if(w.prestige>=7||w.cycle<Season.PRESTIGE[w.prestige])return "Not enough new deliveries.";
   w.prestige++;w.cycle=0;Arrays.fill(m.skills,0);m.xpOffset=m.cropXP+m.wheat;
   m.mill=0;w.oven=0;w.auto=false;return "Prestige "+w.prestige+" earned!";
  }
  return "Action unavailable.";
 }
 void production(Member m){
  var w=m.account;m.process();if(season.event==3)m.process();
  if(!w.auto||w.oven==0)return;
  long rate=1L<<(w.oven-1),baked=Math.min(rate,w.dough);
  w.bread+=baked;w.dough-=baked;
  long n=Math.min(rate,m.flour/4);w.dough+=n;m.flour-=4*n;
 }
 static final Gson JSON=new Gson();
 static final int[] VALUE={1,2,4,8,32,256,2048}, SPEED={3,30,120,3000};
 static final int[] COST={10,50,200,1500,15000,300000,100,10000,300000};
 static final int[] MILES={64,256,1024,4096,16384,65536,100000,150000,250000,400000,650000,1000000};
 static final long[] GOALS={1000000,10000000,100000000,1000000000};
 static String fmt(long n){return String.format(Locale.US,"%,d",n);}
 static String label(int i){return i<6?"Value x"+VALUE[i+1]:i<9?"Growth "+SPEED[i-5]:"Wheat King";}
 static final int[] PRICES={24,128,256,512,16,32,80,1200,128,160,96,1500};
 static final String[] GOODS={"Field kit","Sowing kit","Reaper kit","Estate kit","16 seeds","8 bone meal","Water bucket","Diamond","Commission","Reach","Patron","Bulk banking"};
 static final String[] DESC={"Stone hoe, 12 seeds, 4 bone meal","Sowing Wand and 32 seeds","Reaper and 16 bone meal","Both tools, water, 64 seeds, 64 meal","Plant more rows","Speed up growth","Irrigate your fields","One diamond","+25% personal earnings per tier","+1 tool radius and 32 crops per tier","+10% shared earnings per tier","Bank inventory wheat from Crowns"};
 static final String[] JOBS={"Deliver wheat","Sow with wand","Reap with hoe","Spend coins"};
 static final int[][] TARGETS={{8,64,256,1024,4096,16384,65536,250000},{32,128,512,2048,8192,32768,131072,524288},{32,128,512,2048,8192,32768,131072,524288},{24,128,512,1500,4000,8000,16000,32000}};
 static final int[] REWARDS={8,20,48,100,240,500,1000,2000};
 static class Member extends Progress {
  Season.Account account=new Season.Account();
  boolean spentPoints(){return Arrays.stream(skills).sum()>0;}
  String action(int a){
   if(a>=60&&a<72){
    int i=a-60;
    if(!unlocked(i))return "Buy two ranks in the previous skill.";
    if(skills[i]>=3||points(wheat)<1)return "Maxed or no points available.";
    skills[i]++;return NODES[i]+" upgraded";
   }
   if(a==72){
    if(!spentPoints())return "No points spent.";
    if(coins<Season.RESPEC)return "Need 100 personal coins.";
    coins-=Season.RESPEC;spent+=Season.RESPEC;Arrays.fill(skills,0);return "Points returned. Paid 100 coins.";
   }
   if(a==73){
    int cost=millPrice();if(cost<0||coins<cost)return "Mill maxed or insufficient coins.";
    coins-=cost;spent+=cost;mill++;return "Mill upgraded to level "+mill;
   }
   if(a==75){
    if(charge<128||boost>0)return "Surge is not ready.";
    boost=64;charge=0;return "Surge active for the next 64 wheat";
   }
   if(a==74){
    if(flour==0)return "Nothing to collect yet.";
    long n=flour;coins+=n;flour=0;return "+"+fmt(n)+" mill coins";
   }
   if(a>=80&&a<84){
    int i=a-80,cost=forgePrice(i);
    if(cost<0||shards<cost)return "Maxed or insufficient salvage.";
    shards-=cost;gear[i]++;return RARITY[gear[i]]+" "+SLOT[i]+" forged";
   }
   return "Unavailable";
  }
  long harvest(int count,java.util.random.RandomGenerator rng){return harvest(count,rng,false);}
  long harvest(int count,java.util.random.RandomGenerator rng,boolean surge){
   account.advance(1,count);
   charge=Math.min(128,charge+count);harvested+=count;int amount=count*(100+skills[0]*25)+carryXP;cropXP+=amount/100;carryXP=amount%100;
   long reward=0;
   for(int k=0;k<count;k++){
    int mutation=mutate(rng.nextInt(2000000)/(surge?3:1));
    if(mutation>=0)reward+=BONUS[mutation]*(100+skills[4]*30)/100;
    if(++dry>=160||rng.nextInt(10000)<100+20*skills[5]){
     dry=0;equip(rng.nextInt(4),rarity(rng.nextInt(1000)),rng.nextInt(5));
    }
   }
   return reward;
  }
  String name=""; long wheat,earned; int rank; long coins,planted,reaped,spent;
  int carry;
  int[] perks=new int[4], jobs=new int[4];
  long progress(int i){return switch(i){case 0->wheat;case 1->planted;case 2->reaped;default->spent;};}
  int price(int i){int n=listPrice(i);return n<0?-1:n*(100-5*skills[8])/100;}
  int listPrice(int i){
   if(i<8)return PRICES[i];
   int level=perks[i-8];
   return level>=(i==11?1:4)?-1:PRICES[i]*(1<<level);
  }
  boolean pay(int i){
   if(i<0||i>=12)return false;
   int cost=price(i);if(cost<0||coins<cost)return false;
   coins-=cost;spent+=cost;
   if(i>=8)perks[i-8]++;
   return true;
  }
  int reward(int i){
   if(jobs[i]>=TARGETS[i].length||progress(i)<TARGETS[i][jobs[i]])return 0;
   int gain=REWARDS[jobs[i]++];coins+=gain;return gain;
  }
 }
 Map<String,Member> members=new LinkedHashMap<>();
 long bank,earned;
 int val,speed,crowns;
 boolean globalTicks=false, endlessDay=false;
 long goal(){return GOALS[Math.min(3,crowns)];}
 Member member(String id,String name){
  Member m=members.computeIfAbsent(id,k->new Member());m.name=name;return m;
 }
 long deposit(Member m,int count){
  m.grain+=count;m.account.advance(0,count);m.account.cycle+=count;
  int extra=Math.min(count,m.boost);m.boost-=extra;
  long scaled=(long)(count+2*extra)*(4+m.perks[0])*(m.payRate()+25*m.account.prestige)*(season.event==0?2:1)+m.carryCoins;
  long quarters=scaled/100+m.carry;m.carryCoins=(int)(scaled%100);
  m.coins+=quarters/4;m.carry=(int)(quarters%4);
  long credit=(long)count*VALUE[val]*(season.event==2?2:1)*(100+10*m.rank+10*m.perks[2]+15*m.skills[7])/100;
  bank+=credit;earned+=credit;m.earned+=credit;m.wheat+=count;return credit;
 }
 boolean rank(Member m){
  if(m.rank>=MILES.length||m.wheat<MILES[m.rank])return false;
  m.rank++;return true;
 }
 boolean owned(int i){return i<6?val>i:speed>i-6;}
 String buy(int i){
  if(i<0||i>=9||owned(i))return "Already unlocked.";
  if(bank<COST[i])return "Need "+fmt(COST[i]-bank)+" more credits.";
  bank-=COST[i];if(i<6)val=i+1;else speed=i-5;return null;
 }
 boolean crown(){
  if(crowns>=4||bank<goal())return false;
  crowns++;return true;
 }
 record View(long bank,long earned,int val,int speed,int crowns,long goal,boolean globalTicks,
             Season.Board board,Member me,String[] top,String note){}
 View view(Member m,String note){
  String[] top=members.values().stream().sorted(Comparator.comparingLong((Member a)->a.wheat).reversed())
    .limit(5).map(a->a.name+"   "+fmt(a.wheat)).toArray(String[]::new);
  return new View(bank,earned,val,speed,crowns,goal(),globalTicks,season.board(members,m),m,top,note);
 }
 static Farm load(Path path){
  try{
   if(!Files.exists(path))return new Farm();
   Farm f=JSON.fromJson(Files.readString(path),Farm.class);
   if(f==null||f.val<0||f.val>6||f.speed<0||f.speed>3||f.crowns<0||f.crowns>4||f.bank<0||f.members==null)throw new IllegalArgumentException("Invalid Harvest save");
   return f;
  }catch(IOException e){throw new UncheckedIOException(e);}
 }
 void save(Path path)throws IOException{
  Path tmp=path.resolveSibling("harvest.tmp");
  Files.writeString(tmp,JSON.toJson(this));
  Files.move(tmp,path,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
 }
}
