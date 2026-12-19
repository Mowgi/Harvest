package harvest;
import java.util.*;
import static harvest.Farm.*;
import static harvest.Progress.*;
class Season {
 static final String[] EVENTS={"Golden hour","Mutation surge","Harvest festival","Mill rush","Royal demand","Super bloom","Traveling merchant"};
 static final String[] EFFECTS={"Double delivery coins","Triple mutation odds","Double shared credits","Double milling speed","Double contract rewards","Extra local growth","Buy 5 salvage for 120 coins"};
 static final int[] CONTRACT={256,128,4096,2048},PAY={100,80,1800,1200};
 static final String[] TASK={"Deliver","Harvest","Deliver","Harvest"};
 static final long[] PRESTIGE={100000,500000,1000000,5000000,10000000,25000000,100000000};
 static final int RESPEC=100;
 static class Account{
  int theme,prestige,oven;boolean auto;
  long dough,bread,day=-1,week=-1,cycle;
  long[] done=new long[4],stock=new long[5];
  boolean[] claimed=new boolean[4];
  void roll(long today){
   if(today!=day){day=today;for(int i=0;i<2;i++){done[i]=0;claimed[i]=false;}}
   if((today+3)/7!=week){week=(today+3)/7;for(int i=2;i<4;i++){done[i]=0;claimed[i]=false;}}
  }
  void advance(int kind,int n){roll(today());done[kind]+=n;done[kind+2]+=n;}
  int ovenCost(){return oven>=8?-1:128<<oven;}
 }
 static long today(){return System.currentTimeMillis()/86400000L;}
 static class Lot {
  int id,item,price,mode;long end;String owner,bid="";
  int ask(){return bid.isEmpty()?price:price+Math.max(1,price/10);}
 }
 int event=-1,remaining=300,serial=10000;
 long clock;
 List<Lot> lots=new ArrayList<>();
 int[] last=new int[5],prior=new int[5],older=new int[5];
 void settle(int k,int price){older[k]=prior[k];prior[k]=last[k];last[k]=price;}
 static String time(long n){return String.format(Locale.ROOT,"%d:%02d",n/60,n%60);}
 void second(Map<String,Member> users){
  clock++;
  if(--remaining<=0){
   if(event<0){event=java.util.concurrent.ThreadLocalRandom.current().nextInt(EVENTS.length);remaining=600;}
   else{event=-1;remaining=java.util.concurrent.ThreadLocalRandom.current().nextInt(2700,5401);}
  }
  lots.removeIf(l->{
   if(l.end>clock)return false;
   Member seller=users.get(l.owner);
   if(!l.bid.isEmpty()){seller.coins+=l.price;users.get(l.bid).account.stock[l.item]++;settle(l.item,l.price);}
   else if(l.mode==1)seller.coins+=l.price;else seller.account.stock[l.item]++;
   return true;
  });
 }
 String trade(Map<String,Member> users,String id,int a){
  Member m=users.get(id);var w=m.account;
  if(a>=1000&&a<4000){
   int mode=a/1000-1,k=(a%1000)/100,price=a%100;
   if(k>=5||price<1||price>99||lots.size()>=40||serial>=Integer.MAX_VALUE-2)return "Order unavailable.";
   if(lots.stream().filter(l->l.owner.equals(id)).count()>=4)return "Four orders per player.";
   price*=Math.max(1,BONUS[k]/5);
   if(mode==1){if(m.coins<price)return "Need more coins.";m.coins-=price;}
   else{if(w.stock[k]<1)return "Store a mutation first.";w.stock[k]--;}
   Lot l=new Lot();l.owner=id;l.item=k;l.id=++serial;l.mode=mode;l.price=price;l.end=clock+(mode==2?600:86400);
   lots.add(l);return "Order posted.";
  }
  Lot l=lots.stream().filter(o->o.id==a).findFirst().orElse(null);
  if(l==null)return "Listing changed. Refresh and try again.";
  Member owner=users.get(l.owner);int k=l.item;
  if(id.equals(l.owner)){
   if(!l.bid.isEmpty())return "A live bid locks this auction.";
   if(l.mode==1)m.coins+=l.price;else w.stock[k]++;
   lots.remove(l);return "Order cancelled and returned.";
  }
  if(l.mode==2){
   int ask=l.ask();if(l.price>=100000000||serial>=Integer.MAX_VALUE-2||m.coins<ask||id.equals(l.bid))return "Cannot bid.";
   if(!l.bid.isEmpty())users.get(l.bid).coins+=l.price;
   m.coins-=ask;l.price=ask;l.bid=id;l.id=++serial;return "Bid placed.";
  }
  if(l.mode==1){
   if(w.stock[k]<1)return "Store this variety first.";
   w.stock[k]--;m.coins+=l.price;owner.account.stock[k]++;
  }else{
   if(m.coins<l.price)return "Need more coins.";
   m.coins-=l.price;w.stock[k]++;owner.coins+=l.price;
  }
  settle(k,l.price);lots.remove(l);return "Trade complete. Check your vault.";
 }
 record Offer(int id,int item,int price,int mode,String owner,boolean mine,boolean leading,long left){}
 record Board(int event,int remaining,int[] last,int[] prior,int[] older,Offer[] offers){}
 Board board(Map<String,Member> users,Member m){
  return new Board(event,remaining,last,prior,older,lots.stream().map(l->new Offer(l.id,l.item,l.ask(),l.mode,users.get(l.owner).name,users.get(l.owner)==m,users.get(l.bid)==m,l.end-clock)).toArray(Offer[]::new));
 }
}
