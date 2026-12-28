package forest.yggdrasil;

import com.mojang.serialization.Codec;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.InteractGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.LookAtTradingPlayerGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.TradeWithPlayerGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * Who lives in an inhabited branch. A trader of its own, not a villager: villager mods must not turn it into something
 * else or walk it out of its room. It stays within a few blocks of home, never despawns, and monsters cannot hurt it.
 */
public final class BranchKeeper extends AbstractVillager {
    private static final int ROAM = 6;

    private BranchShape.Variant variant = BranchShape.Variant.TEMPERATE;
    private BlockPos home;
    /** Players who have had their one root key from this keeper. */
    private final Set<UUID> keyBuyers = new HashSet<>();
    private long restockDay = -1;
    private boolean opening;

    public BranchKeeper(EntityType<? extends BranchKeeper> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    public static EntityType.Builder<BranchKeeper> builder() {
        return EntityType.Builder.<BranchKeeper>of(BranchKeeper::new, MobCategory.MISC)
            .sized(0.6F, 1.95F).eyeHeight(1.62F).clientTrackingRange(10);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MOVEMENT_SPEED, 0.5).add(Attributes.FOLLOW_RANGE, 48);
    }

    /** Called once, when the room is built. */
    void settle(BranchShape.Variant look, BlockPos at) {
        variant = look;
        home = at.immutable();
        setHomeTo(home, ROAM);
    }

    BranchShape.Variant variant() { return variant; }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new TradeWithPlayerGoal(this));
        goalSelector.addGoal(1, new LookAtTradingPlayerGoal(this));
        goalSelector.addGoal(2, new PanicGoal(this, 0.5));
        goalSelector.addGoal(3, new MoveTowardsRestrictionGoal(this, 0.35));
        goalSelector.addGoal(8, new WaterAvoidingRandomStrollGoal(this, 0.35));
        goalSelector.addGoal(9, new InteractGoal(this, Player.class, 3.0F, 1.0F));
        goalSelector.addGoal(10, new LookAtPlayerGoal(this, Mob.class, 8.0F));
    }

    /**
     * The shop is stocked on a player's first visit and not before. Vanilla asks for the offers while it saves the entity,
     * which during world generation would chart a map and take a map id on a worker thread.
     */
    @Override
    public MerchantOffers getOffers() {
        if (offers == null && !opening) return new MerchantOffers();
        return super.getOffers();
    }

    private void stock() {
        opening = true;
        try {
            getOffers();
        } finally {
            opening = false;
        }
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!isAlive() || isTrading() || player.isSecondaryUseActive()) return super.mobInteract(player, hand);
        if (!level().isClientSide()) {
            stock();
            if (getOffers().isEmpty()) return InteractionResult.CONSUME;
            // The key line is the only one that differs between players: sold out for those who had theirs.
            for (MerchantOffer offer : getOffers())
                if (KeeperTrades.isKey(offer)) {
                    if (keyBuyers.contains(player.getUUID())) offer.setToOutOfStock();
                    else offer.resetUses();
                }
            setTradingPlayer(player);
            openTradingScreen(player, getDisplayName(), 1);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected void updateTrades(ServerLevel level) {
        getOffers().addAll(KeeperTrades.offers(level, this));
    }

    @Override
    protected void rewardTradeXp(MerchantOffer offer) {
        if (KeeperTrades.isKey(offer) && getTradingPlayer() != null) keyBuyers.add(getTradingPlayer().getUUID());
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        // New stock with every new day of the day clock, as villagers get it: sleeping through a night brings it on.
        long day = level.getOverworldClockTime() / 24000;
        if (day == restockDay) return;
        restockDay = day;
        for (MerchantOffer offer : getOffers())
            if (!KeeperTrades.isKey(offer)) offer.resetUses();
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        // Players and commands can; monsters cannot, or every keeper would be gone before anyone finds the branch.
        return !(source.getEntity() instanceof Mob) && super.hurtServer(level, source, amount);
    }

    @Override
    public boolean removeWhenFarAway(double distance) { return false; }

    @Override
    public boolean showProgressBar() { return false; }

    @Override
    public AgeableMob getBreedOffspring(ServerLevel level, AgeableMob other) { return null; }

    @Override
    protected SoundEvent getAmbientSound() { return isTrading() ? SoundEvents.VILLAGER_TRADE : SoundEvents.VILLAGER_AMBIENT; }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.VILLAGER_HURT; }

    @Override
    protected SoundEvent getDeathSound() { return SoundEvents.VILLAGER_DEATH; }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putString("Variant", variant.name());
        if (home != null) output.putLong("Home", home.asLong());
        output.store("KeyBuyers", Codec.STRING.listOf(), keyBuyers.stream().map(UUID::toString).toList());
        output.putLong("RestockDay", restockDay);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        String look = input.getStringOr("Variant", "");
        for (var v : BranchShape.Variant.values()) if (v.name().equals(look)) variant = v;
        input.getLong("Home").ifPresent(at -> settle(variant, BlockPos.of(at)));
        keyBuyers.clear();
        for (String entry : input.read("KeyBuyers", Codec.STRING.listOf()).orElse(List.of()))
            try {
                keyBuyers.add(UUID.fromString(entry));
            } catch (IllegalArgumentException ignored) {
                // A hand-edited entry that is not a UUID names nobody.
            }
        restockDay = input.getLongOr("RestockDay", restockDay);
    }
}
