package dev.scqffold.mcperf.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.scqffold.mcperf.log.ReloadLogger;
import dev.scqffold.mcperf.log.ReloadTimers;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.ReloadInstance;
import net.minecraft.server.packs.resources.ReloadableResourceManager;
import net.minecraft.util.Unit;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ReloadableResourceManager.class)
abstract class ReloadableResourceManagerMixin {
	@WrapMethod(method = "createReload")
	private ReloadInstance mcperf$timeReload(
			Executor backgroundExecutor, Executor mainThreadExecutor, CompletableFuture<Unit> initialTask, List<PackResources> packs,
			Operation<ReloadInstance> original) {
		long start = System.nanoTime();
		ReloadLogger.beginReload();
		ReloadTimers.begin(start);
		ReloadInstance reload = original.call(backgroundExecutor, mainThreadExecutor, initialTask, packs);
		ReloadLogger.logWhenDone(reload, packs, start);
		ReloadTimers.logWhenDone(reload);
		return reload;
	}
}
