package harvest;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.resources.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.ItemLore;
import java.util.*;
import static harvest.Progress.*;

final class Grains {
 static final Item[] ITEMS=new Item[5];
 static ItemLore lore(String... lines){return new ItemLore(Arrays.stream(lines).<Component>map(Component::literal).toList());}
 static void init(){
  for(int i=0;i<5;i++){
   var id=Identifier.parse("harvest:"+MUT[i].toLowerCase(Locale.ROOT)+"_wheat");
   var key=ResourceKey.create(Registries.ITEM,id);
   ITEMS[i]=Registry.register(BuiltInRegistries.ITEM,key,new Item(new Item.Properties().setId(key)
    .component(DataComponents.LORE,lore("Harvest mutation • "+MUT[i],"Right-click in air to sell this stack.","Base "+BONUS[i]+" coins each. Alchemy boosts payout.","Or trade it in H > Market."))));
  }
 }
 static int index(ItemStack a){for(int i=0;i<5;i++)if(a.getItem()==ITEMS[i])return i;return -1;}
 static void describe(ItemStack a,int i){
  if(i<0||i>11)return;
  String[] details=i<9?new String[]{i<6?"Set shared value to x"+Farm.VALUE[i+1]+" per wheat.":"Accelerate wheat growth to tier "+(i-5)+".","Use in air to spend "+Farm.fmt(Farm.COST[i])+" shared credits."}:
   i==9?new String[]{"Right-click in air at the shared target.","Claim a crown without spending the bank."}:
   i==10?new String[]{"Right-click wheat to reap ripe plants.","Tills soil and never breaks.","First crown enables offhand seed replanting."}:
   new String[]{"Hold wheat seeds in your offhand.","Right-click farmland to plant a field."};
  a.set(DataComponents.LORE,lore(details));
 }
}
