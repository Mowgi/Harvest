package harvest.mixin;
import net.minecraft.world.level.block.FarmlandBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
@Mixin(FarmlandBlock.class)
abstract class KeepSoil {
 @ModifyConstant(method="fallOn",constant=@Constant(floatValue=0.512F),require=1)
 private float harvest$preventTrample(float threshold){return Float.MAX_VALUE;}
}
