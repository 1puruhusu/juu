package com.puruhusu.juu.tank;

import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** 右クリックした地面に戦車を置く。 */
public class TankItem extends Item {
    public TankItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        if (level.isClientSide) return InteractionResult.SUCCESS;
        Vec3 at = Vec3.atBottomCenterOf(context.getClickedPos().relative(context.getClickedFace()));
        TankEntity tank = TankRegistry.TANK.get().create(level);
        if (tank == null) return InteractionResult.FAIL;
        float yaw = context.getPlayer() == null ? 0 : context.getPlayer().getYRot();
        tank.moveTo(at.x, at.y, at.z, yaw, 0);
        if (!level.noCollision(tank)) return InteractionResult.FAIL;   // 狭い場所には置けない
        level.addFreshEntity(tank);
        if (context.getPlayer() == null || !context.getPlayer().getAbilities().instabuild) context.getItemInHand().shrink(1);
        return InteractionResult.CONSUME;
    }
}
