package io.github.ratherzenith.mobhose.mixin.jei;

import java.util.List;
import java.util.Set;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * Picks the JEI layout mixin that matches the installed JEI version: modern JEI (15.75+) has
 * {@code RecipeGuiGrid} and a grid based layout, older JEI uses the simple list layout.
 */
public class JeiMixinPlugin implements IMixinConfigPlugin {

    private static Boolean modernJei;

    private static boolean isModernJei() {
        if (modernJei == null) {
            try {
                Class.forName("mezz.jei.gui.recipes.RecipeGuiGrid", false, JeiMixinPlugin.class.getClassLoader());
                modernJei = Boolean.TRUE;
            } catch (Throwable t) {
                modernJei = Boolean.FALSE;
            }
        }
        return modernJei;
    }

    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (mixinClassName.endsWith(".RecipeGuiLayoutsMixin1549"))
            return !isModernJei();
        if (mixinClassName.endsWith(".RecipeGuiLayoutsMixin1575"))
            return isModernJei();
        return true;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}
