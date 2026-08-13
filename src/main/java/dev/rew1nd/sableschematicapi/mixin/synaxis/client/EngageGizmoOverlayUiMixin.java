package dev.rew1nd.sableschematicapi.mixin.synaxis.client;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.Horizontal;
import com.lowdragmc.lowdraglib2.gui.ui.data.Vertical;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.rew1nd.sableschematicapi.compat.synaxis.welddoor.client.WeldDoorClientState;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.verr1.synaxis.foundation.gizmo.client.EngageGizmoOverlayUi", remap = false)
public abstract class EngageGizmoOverlayUiMixin {
    @ModifyConstant(method = "constraintPanelHeight", constant = @Constant(floatValue = 68.0F), require = 0)
    private static float sablePhotomancy$makeRoomForDoorMode(final float original) {
        return original + 90.0F;
    }

    @Inject(method = "constraintPanel", at = @At("RETURN"), require = 0)
    private static void sablePhotomancy$addDoorModeButton(final Button weldButton,
                                                           final CallbackInfoReturnable<UIElement> cir) {
        final UIElement panel = cir.getReturnValue();
        if (panel == null) {
            return;
        }

        WeldDoorClientState.resetLocal();
        final Button doorButton = new Button() {
            @Override
            public void screenTick() {
                super.screenTick();
                this.setText(WeldDoorClientState.label());
                // This panel is constructed while Synaxis is still in FIXED mode.
                // Synaxis only refreshes its own rows after the mode changes, so
                // disabling here leaves this injected button permanently inert.
                this.setActive(true);
            }
        };
        doorButton.setId("sable_photomancy_weld_door_mode");
        doorButton.setText(WeldDoorClientState.label());
        doorButton.setActive(true);
        doorButton.textStyle(style -> style
                .textColor(-1446153)
                .textShadow(false)
                .fontSize(8.0F)
                .textAlignHorizontal(Horizontal.CENTER)
                .textAlignVertical(Vertical.CENTER));
        doorButton.layout(layout -> {
            layout.widthPercent(100.0F);
            layout.height(14.0F);
        });
        doorButton.setOnClick(event -> {
            WeldDoorClientState.toggle();
            doorButton.setText(WeldDoorClientState.label());
        });

        final Button curveButton = new Button() {
            @Override
            public void screenTick() {
                super.screenTick();
                this.setText(WeldDoorClientState.curveLabel());
                this.setVisible(WeldDoorClientState.supported());
            }
        };
        curveButton.setId("sable_photomancy_weld_door_curve");
        curveButton.setText(WeldDoorClientState.curveLabel());
        styleButton(curveButton);
        curveButton.setOnClick(event -> {
            WeldDoorClientState.cycleCurve();
            curveButton.setText(WeldDoorClientState.curveLabel());
        });

        final UIElement customCurve = new UIElement().layout(layout -> {
            layout.widthPercent(100.0F);
            layout.height(32.0F);
            layout.flexDirection(FlexDirection.COLUMN);
            layout.gapAll(2.0F);
        });
        customCurve.setId("sable_photomancy_weld_door_custom_curve");
        final UIElement firstRow = curveRow("P1", 0, 1);
        final UIElement secondRow = curveRow("P2", 2, 3);
        customCurve.addChildren(firstRow, secondRow);

        final UIElement curveSettings = new UIElement() {
            @Override
            public void screenTick() {
                super.screenTick();
                this.setVisible(WeldDoorClientState.supported());
                customCurve.setVisible(WeldDoorClientState.customCurve());
            }
        }.layout(layout -> {
            layout.widthPercent(100.0F);
            layout.heightAuto();
            layout.flexDirection(FlexDirection.COLUMN);
            layout.gapAll(2.0F);
        });
        curveSettings.addChildren(curveButton, customCurve);

        final int actionIndex = Math.max(0, panel.getSafeChildren().size() - 1);
        panel.addChildAt(doorButton, actionIndex);
        panel.addChildAt(curveSettings, actionIndex + 1);
    }

    private static UIElement curveRow(final String label, final int firstIndex, final int secondIndex) {
        final UIElement row = new UIElement().layout(layout -> {
            layout.widthPercent(100.0F);
            layout.height(14.0F);
            layout.flexDirection(FlexDirection.ROW);
            layout.alignItems(AlignItems.CENTER);
            layout.gapAll(3.0F);
        });
        final Label rowLabel = new Label();
        rowLabel.setText(Component.literal(label));
        rowLabel.textStyle(style -> style.textColor(-4734508).textShadow(false).fontSize(7.0F));
        rowLabel.layout(layout -> {
            layout.width(14.0F);
            layout.height(12.0F);
        });
        row.addChildren(rowLabel, curveField(firstIndex), curveField(secondIndex));
        return row;
    }

    private static TextField curveField(final int index) {
        final TextField field = new TextField();
        field.setId("sable_photomancy_weld_door_curve_" + index);
        field.setText(WeldDoorClientState.curveValue(index));
        field.setTextValidator(value -> {
            try {
                final double parsed = Double.parseDouble(value);
                return Double.isFinite(parsed) && parsed >= 0.0D && parsed <= 1.0D;
            } catch (NumberFormatException ignored) {
                return false;
            }
        });
        field.setTextResponder(value -> WeldDoorClientState.setCurveValue(index, value));
        field.textFieldStyle(style -> style.textColor(-1446153).cursorColor(-1446153).textShadow(false).fontSize(7.0F));
        field.layout(layout -> {
            layout.flex(1.0F);
            layout.height(14.0F);
            layout.paddingHorizontal(3.0F);
        });
        return field;
    }

    private static void styleButton(final Button button) {
        button.textStyle(style -> style
                .textColor(-1446153)
                .textShadow(false)
                .fontSize(8.0F)
                .textAlignHorizontal(Horizontal.CENTER)
                .textAlignVertical(Vertical.CENTER));
        button.layout(layout -> {
            layout.widthPercent(100.0F);
            layout.height(14.0F);
        });
    }
}
