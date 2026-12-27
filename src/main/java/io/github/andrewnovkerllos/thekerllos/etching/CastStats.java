// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.etching;

import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import io.github.andrewnovkerllos.thekerllos.mana.equipment.EquipmentManaBonusService;
import io.github.andrewnovkerllos.thekerllos.mana.equipment.EquipmentManaRegistry;
import io.github.andrewnovkerllos.thekerllos.network.ManaSyncService;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;

/** 施法时复制刻印净值。发射后仅从实体取值，避免换手借用另一把武器。 */
public final class CastStats {
    private static final String KEY="thekerllos:cast_stats";
    private static final String TIMER="thekerllos:etch_";
    public static final CastStats EMPTY=new CastStats(new CompoundTag());
    private final CompoundTag totals;

    private CastStats(CompoundTag tag) { totals=tag; }

    // 只缓存最近一组新版词条，比较完整列表，避免持有期间每刻重复构造映射。
    private record Cached(net.minecraft.nbt.ListTag ids, CastStats stats) {}
    private static final ThreadLocal<Cached> CACHE = new ThreadLocal<>();

    public static CastStats of(ItemStack stack) {
        var root = stack.getTagElement(EtchingData.TAG_ROOT);
        if (stack.isEmpty() || root == null || !(root.get("AppliedIds") instanceof net.minecraft.nbt.ListTag list)
                || list.isEmpty()) return EMPTY;
        Cached cached = CACHE.get();
        if (cached != null && cached.ids.equals(list)) return cached.stats;
        CompoundTag sum = new CompoundTag();
        boolean legacy = false;
        for (int i = 0; i < list.size(); i++) {
            var entry = InscriptionPool.get(list.getString(i));
            if (entry == null) legacy = true;
            else entry.values().forEach((key, value) -> sum.putInt(key, sum.getInt(key) + value));
        }
        if (legacy) {
            var old = EtchingProfile.legacy(stack, EtchingData.peekAppliedIds(stack));
            sum.putDouble("oldFirst", old.firstStrikeBonus());
            sum.putDouble("oldExecute", old.executeBonus());
            sum.putDouble("oldStand", old.lastStandBonus());
            sum.putDouble("oldHigh", old.highHpPenalty());
            sum.putDouble("oldKill", old.killManaRestore());
            EquipmentManaRegistry.costOf(stack).ifPresent(cost -> sum.putInt("school", cost.attribute().ordinal()));
        }
        CastStats result = new CastStats(sum);
        if (!legacy) CACHE.set(new Cached(list.copy(), result));
        return result;
    }

    EtchingProfile legacyProfile() {
        if (!totals.contains("oldKill")) return EtchingProfile.EMPTY;
        return new EtchingProfile(0, 0, 0, 0, 0, totals.getDouble("oldExecute"), totals.getDouble("oldFirst"),
                totals.getDouble("oldStand"), totals.getDouble("oldHigh"), totals.getDouble("oldKill"));
    }

    public void saveBalance(Player player) {
        player.getPersistentData().put("thekerllos:balance_stats", totals.copy());
    }

    public static CastStats balance(Player player) {
        return new CastStats(player.getPersistentData().getCompound("thekerllos:balance_stats"));
    }

    public static ItemStack held(LivingEntity player) {
        ItemStack main=player.getMainHandItem();
        return main.getTagElement(EtchingData.TAG_ROOT)!=null && EtchingData.hasAnyProgress(main)
                ? main : player.getOffhandItem();
    }

    public int get(String key) { return totals.getInt(key); }
    public double pct(String key) { return get(key)/100.0; }
    public int ticks(String key,int base) { return Math.max(1,(int)Math.round(base*(1+pct(key)))); }
    public float radius(double base) { return (float) Math.max(0, base * (1 + pct("radius"))); }
    public float skill(float fixed) { return (float) Math.max(0, fixed * (1 + pct("skill") + pct("direct"))); }

    public void attach(Entity entity) {
        if(this==EMPTY) return;
        CompoundTag copy=totals.copy();
        copy.putDouble("x",entity.getX());
        copy.putDouble("y",entity.getY());
        copy.putDouble("z",entity.getZ());
        entity.getPersistentData().put(KEY,copy);
    }

    public static CastStats from(Entity entity) {
        if(entity==null || !entity.getPersistentData().contains(KEY)) return EMPTY;
        return new CastStats(entity.getPersistentData().getCompound(KEY));
    }

    public void launch(Entity shot,boolean vanillaBow) {
        if(this==EMPTY) return;
        attach(shot);
        // 负弹射物速度叠加时保底 10% 初速，避免提前 discard 吞毁潮汐之誓或误触逆命之弩射失惩罚。
        double speed = Math.max(0.1D, 1.0D + pct("velocity"));
        if(speed==1) return;
        shot.setDeltaMovement(shot.getDeltaMovement().scale(speed));
        if(vanillaBow && shot instanceof AbstractArrow arrow) arrow.setBaseDamage(arrow.getBaseDamage()/speed);
    }

    public float projectile(Entity target,float fixed,boolean skill) {
        if(this==EMPTY)return fixed;
        double distance=target.distanceToSqr(totals.getDouble("x"),totals.getDouble("y"),totals.getDouble("z"));
        double bonus=pct("shot")+pct("direct")+(skill?pct("skill"):0);
        if(distance>225)bonus+=pct("far");
        if(distance<64)bonus+=pct("near8");
        if(distance<25)bonus+=pct("near5");
        if(target instanceof LivingEntity victim && victim.getHealth()>=victim.getMaxHealth()-0.01F)bonus+=pct("full");
        return (float) Math.max(0, fixed * (1 + bonus));
    }

    public boolean canPayLife(Player player) { return get("hpCost")==0 || player.getHealth()>get("hpCost"); }

    public void paid(Player player, ItemStack stack,ManaAttribute attr,int paid) {
        if(this==EMPTY||player.level().isClientSide)return;
        var data=player.getPersistentData();
        long now=player.level().getGameTime();
        if(get("hpCost")>0)player.setHealth(player.getHealth()-get("hpCost"));
        if(get("refund")>0 && paid>0){
            int refund = Math.min(paid, (int) Math.min(Integer.MAX_VALUE, (long) paid * get("refund") / 100L));
            if (refund > 0) {
                var peek = ManaStorage.peekPlayerTag(player);
                int current = ManaStorage.get(peek, attr);
                int cap = EquipmentManaBonusService.effectiveCapacityOf(player, attr);
                long globalRoom = Math.max(0L, ManaStorage.playerMax() - ManaStorage.totalExcept(peek, attr));
                int ceiling = (int) Math.min(cap, globalRoom);
                int next = Math.min(ceiling, (int) Math.min(Integer.MAX_VALUE, (long) current + refund));
                if (next > current) {
                    ManaStorage.set(ManaStorage.playerTag(player), attr, next);
                    if (player instanceof ServerPlayer sp) {
                        ManaSyncService.sendIfChanged(sp);
                    }
                }
            }
        }
        if(get("heal")>0 && now>=data.getLong(TIMER+"heal")){
            player.heal(get("heal"));
            data.putLong(TIMER+"heal",now+200);
        }
        if(get("absorb")>0 && now>=data.getLong(TIMER+"ward")){
            int absorb = get("absorb");
            int amp = Math.max(0, (absorb + 3) / 4 - 1);
            float before = player.getAbsorptionAmount();
            player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 120, amp));
            float expected = Math.max(before, (float) absorb);
            if (player.getAbsorptionAmount() > expected) {
                player.setAbsorptionAmount(expected);
            }
            data.putLong(TIMER+"ward",now+300);
        }
        if(get("hasteSec")>0)player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED,20*get("hasteSec")));
        if(get("slowSec")>0)player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,20*get("slowSec")));
        if(get("vuln")>0){
            data.putLong(TIMER+"vulnerable",now+100);
            data.putInt(TIMER+"penalty",get("vuln"));
        }
        if(get("pauseSec")>0)data.putLong(TIMER+"pause"+attr.id(),now+20L*get("pauseSec"));
        if(get("burst")>0){
            data.putLong(TIMER+"burst"+attr.id(),now+100);
            data.putInt(TIMER+"gain"+attr.id(),get("burst"));
        }
        if(get("wear")>0 && stack.isDamageableItem()){
            var hand=stack==player.getOffhandItem()?net.minecraft.world.InteractionHand.OFF_HAND:net.minecraft.world.InteractionHand.MAIN_HAND;
            stack.hurtAndBreak(get("wear"),player,p->p.broadcastBreakEvent(hand));
        }
    }

    static double vulnerable(LivingEntity entity){
        if(!(entity instanceof Player))return 0;
        var tag=entity.getPersistentData();
        return tag.getLong(TIMER+"vulnerable")>entity.level().getGameTime()?tag.getInt(TIMER+"penalty")/100d:0;
    }

    public static int recover(Player player,ManaAttribute attr,int amount){
        var tag=player.getPersistentData();
        long now=player.level().getGameTime();
        if(tag.getLong(TIMER+"pause"+attr.id())>now)return 0;
        int pct=tag.getLong(TIMER+"burst"+attr.id())>now?tag.getInt(TIMER+"gain"+attr.id()):0;
        ItemStack held=held(player);
        if(EquipmentManaRegistry.costOf(held).map(c->c.attribute()==attr).orElse(false))pct+=of(held).get("regen");
        String carry=TIMER+"carry"+attr.id();
        if(pct==0)return amount;
        if (pct <= -100) return 0;
        long scaled=(long)amount*(100+pct)+tag.getInt(carry);
        tag.putInt(carry,(int)(scaled%100));
        return (int)Math.min(Integer.MAX_VALUE,scaled/100);
    }

    static void repair(ServerPlayer player) {
        ItemStack stack=held(player);
        var data=player.getPersistentData();
        String key=TIMER+"repair";
        if(!stack.isDamaged() || !player.isAlive() || player.isSpectator()
                || of(stack).get("repair")==0){
            if(data.contains(key))data.remove(key);
            return;
        }
        int ticks=data.getInt(key)+1;
        data.putInt(key,ticks%1200);
        if(ticks!=1200)return;
        EquipmentManaRegistry.costOf(stack).ifPresent(cost->{
            var attr=cost.attribute();
            int current=ManaStorage.get(ManaStorage.peekPlayerTag(player),attr);
            if(current-20<ManaStorage.playerMin())return;
            ManaStorage.set(ManaStorage.playerTag(player),attr,current-20);
            stack.setDamageValue(Math.max(0, stack.getDamageValue() - of(stack).get("repair")));
            ManaSyncService.sendIfChanged(player);
        });
    }
}
