package traben.flowing_fluids.mixin;


import com.llamalad7.mixinextras.MixinExtrasBootstrap;
import org.objectweb.asm.tree.ClassNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/**
 * The mixin config plugin, which sets up MixinExtras and leaves out mixins that don't apply to this build.
 */
public class Plugin implements IMixinConfigPlugin {

    private static final Logger log = LoggerFactory.getLogger(Plugin.class);

    @Override
    public void onLoad(final String mixinPackage) {
        MixinExtrasBootstrap.init(); // Initialize Mixin Extras if it isn't already initialized
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    /**
     * Leaves out the Create compatibility mixins in builds without Create, and the placeholder mixins, which target
     * {@link CancelTarget} in versions and loaders where they have nothing to do.
     */
    public boolean shouldApplyMixin(final String targetClassName, final String mixinClassName) {
        //#if !CREATE
        if (mixinClassName.startsWith("traben.flowing_fluids.mixin.mixins.create.")) return false;
        //#endif

        return !targetClassName.equals("traben.flowing_fluids.mixin.CancelTarget");
    }

    @Override
    public void acceptTargets(final Set<String> myTargets, final Set<String> otherTargets) {}

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(final String targetClassName, final ClassNode targetClass, final String mixinClassName, final IMixinInfo mixinInfo) {

    }

    @Override
    public void postApply(final String targetClassName, final ClassNode targetClass, final String mixinClassName, final IMixinInfo mixinInfo) {

    }
}
