package pepjebs.randomized_default_fireworks.mixin;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pepjebs.randomized_default_fireworks.RandomizedDefaultFireworksMod;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;

@Mixin(FireworkRocketEntity.class)
public abstract class FireworkRocketEntityRandomizer extends Projectile {

    @Shadow @Final
    private static EntityDataAccessor<ItemStack> DATA_ID_FIREWORKS_ITEM;

    // Every FireworkRocketEntity constructor that takes an ItemStack ends up here
    @Inject(
            method = "<init>(Lnet/minecraft/world/level/Level;DDDLnet/minecraft/world/item/ItemStack;)V",
            at = @At("TAIL")
    )
    private void randomizeItemStack(Level level, double x, double y, double z, ItemStack stack, CallbackInfo ci) {
        if (!stack.isEmpty() && needsEnriching(stack)) {
            this.entityData.set(DATA_ID_FIREWORKS_ITEM, randomizerImpl(stack));
        }
    }

    // Elytra boost: undo the randomization (unless configured otherwise) so the boost doesn't explode on the player
    @Inject(
            method = "<init>(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/LivingEntity;)V",
            at = @At("TAIL")
    )
    private void unrandomizeIfFlying(Level level, ItemStack stack, LivingEntity attachedTo, CallbackInfo ci) {
        boolean overrideShouldExplode = RandomizedDefaultFireworksMod.CONFIG != null
                && RandomizedDefaultFireworksMod.CONFIG.generateDuringElytra;
        if (!overrideShouldExplode && needsEnriching(stack) && attachedTo.isFallFlying()) {
            this.entityData.set(DATA_ID_FIREWORKS_ITEM, stack.copy());
        }
    }

    /** True for a "plain" rocket: no fireworks component, or one without any explosions. */
    @Unique
    private static boolean needsEnriching(ItemStack stack) {
        Fireworks fireworks = stack.get(DataComponents.FIREWORKS);
        return fireworks == null || fireworks.explosions().isEmpty();
    }

    @Unique
    private static ItemStack randomizerImpl(ItemStack stack) {
        ItemStack copy = stack.copy();
        Fireworks existing = copy.get(DataComponents.FIREWORKS);
        int flightDuration = existing == null ? 1 : existing.flightDuration();
        // Components are immutable records: build a new one rather than mutating the old explosion list
        copy.set(DataComponents.FIREWORKS, new Fireworks(flightDuration, generateRandomExplosions()));
        return copy;
    }

    @Unique
    private static List<FireworkExplosion> generateRandomExplosions() {
        Random random = new Random();
        List<FireworkExplosion> list = new ArrayList<>();
        list.add(generateRandomExplosion(random));
        if (random.nextBoolean()) {
            for (int i = 0; i < random.nextInt(2) + 1; i++) {
                list.add(generateRandomExplosion(random));
            }
        }
        return list;
    }

    @Unique
    private static FireworkExplosion generateRandomExplosion(Random random) {
        // Randomize Flicker & Trail
        int randomFlickerTrail = random.nextInt(10);
        boolean trail = randomFlickerTrail == 7 || randomFlickerTrail == 9;
        boolean flicker = randomFlickerTrail == 8 || randomFlickerTrail == 9;
        return new FireworkExplosion(
                FireworkExplosion.Shape.values()[random.nextInt(FireworkExplosion.Shape.values().length)],
                getRandomColors(random, 1),   // Colors
                getRandomColors(random, 5),   // FadeColors (1 in 5 chance)
                trail,
                flicker);
    }

    @Unique
    private static IntList getRandomColors(Random random, int probChance) {
        IntList colors = new IntArrayList();
        if (random.nextInt(probChance) != 0) {
            return colors;
        }
        colors.add(getRandomDyeColor(random));
        if (random.nextInt(2) == 0) {
            return colors;
        }
        for (int i = 0; i < random.nextInt(3); i++) {
            colors.add(getRandomDyeColor(random));
        }
        return colors;
    }

    @Unique
    private static int getRandomDyeColor(Random random) {
        String blocklistColors = RandomizedDefaultFireworksMod.DEFAULT_BLOCKLIST_COLORS;
        if (RandomizedDefaultFireworksMod.CONFIG != null) {
            blocklistColors = RandomizedDefaultFireworksMod.CONFIG.blocklistColors;
        }
        Set<Integer> idsToAvoid = Arrays.stream(blocklistColors.split(","))
                .map(String::trim)
                .map(name -> DyeColor.byName(name, null))
                .filter(c -> c != null)
                .map(DyeColor::getId)
                .collect(Collectors.toSet());
        if (idsToAvoid.size() >= 16) {
            idsToAvoid.clear(); // every color blocked: ignore the blocklist instead of looping forever
        }
        DyeColor c;
        do {
            c = DyeColor.byId(random.nextInt(16));
        } while (idsToAvoid.contains(c.getId()));
        return FireworkExplosion.defaultFireworkTint(c);
    }

    // Dummy
    public FireworkRocketEntityRandomizer(EntityType<? extends Projectile> entityType, Level level) {
        super(entityType, level);
    }
}
