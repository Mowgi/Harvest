package harvest;
import static harvest.Farm.fmt;
class Progress {
 static final String[] PATHS={"Grower","Botany","Trade","Milling"};
 static final String[] NODES={"Deep roots","Wide sweep","Bounty","Pollination","Alchemy","Discovery","Margin","Co-op","Bargain","Gearing","Flywheel","Refining"};
 static final String[] EFFECT={"+25% crop XP","+16 Reaper capacity","+15% delivery coins","+25% mutation odds","+30% mutation payout","+20% gear drop odds","+10% delivery coins","+15% shared yield","5% shop discount","+25% mill speed","+25% flour output","+50% flour output"};
 static final String[] MUT={"Golden","Crystal","Prismatic","Celestial","Singular"};
 static final int[] BONUS={5,25,100,500,5000},ODDS={800,160,30,9,1};
 static final String[] SLOT={"Scythe","Gloves","Charm","Millstone"};
 static final String[] STAT={"extra crops","coin bonus","extra luck","mill output"};
 static final String[] RARITY={"Empty","Common","Uncommon","Rare","Epic","Legendary"};
 static final int[] COLORS={0xffabc4bc,0xffeeeeee,0xff98df97,0xff78c9ff,0xffda99ff,0xffffce63};
 int[] skills=new int[12],gear=new int[4],quality=new int[4];
 long[] found=new long[5];
 long xpOffset,cropXP,grain,flour,milled,foundGear,shards,harvested;
 int charge,boost,mill,dry,carryMill,carryCoins,carryXP;
 long xp(long wheat){return wheat+cropXP-xpOffset;}
 static long threshold(int level){return 8L*level*level*(level+1);}
 int level(long wheat){int n=0;while(n<30&&xp(wheat)>=threshold(n+1))n++;return n;}
 int points(long wheat){int n=level(wheat);for(int a:skills)n-=a;return n;}
 boolean unlocked(int i){return i%3==0||skills[i-1]>=2;}
 int stars(){int n=0;for(long x:found)if(x>0)n++;return n;}
 int stat(int i){return gear[i]*(i==0?8:i==1?5:10)+quality[i];}
 int payRate(){return 100+skills[2]*15+skills[6]*10+stat(1)+stars()*3;}
 int luck(){return 100+25*skills[3]+stat(2);}
 int capacity(){return 16*skills[1]+stat(0);}
 int millPrice(){return mill>=12?-1:64*(1<<mill);}
 int speed(){return mill==0?0:((1<<mill)*(100+25*skills[9]))/100;}
 int output(){return 100+25*skills[10]+50*skills[11]+stat(3);}
 void process(){
  long n=Math.min(grain,speed());if(n<=0)return;
  grain-=n;milled+=n;long amount=n*output()+carryMill;
  flour+=amount/100;carryMill=(int)(amount%100);
 }
 int mutate(int roll){
  for(int i=4;i>=0;i--){roll-=ODDS[i]*luck();if(roll<0){found[i]++;return i;}}
  return -1;
 }
 int rarity(int roll){return roll<5?5:roll<40?4:roll<160?3:roll<460?2:1;}
 String equip(int slot,int tier,int bonus){
  foundGear++;
  if(tier>gear[slot]||tier==gear[slot]&&bonus>quality[slot]){
   shards+=gear[slot];gear[slot]=tier;quality[slot]=bonus;
   return RARITY[tier]+" "+SLOT[slot]+" equipped";
  }
  shards+=tier;return "+"+tier+" salvage";
 }
 int forgePrice(int i){return gear[i]>=5?-1:2<<gear[i];}
}
