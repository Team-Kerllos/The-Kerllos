// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.ConstructLine.*;
import io.github.andrewnovkerllos.thekerllos.block.ConstructAssemblyCoreBlock.CoreEntity;
import io.github.andrewnovkerllos.thekerllos.block.entity.DissociatorBlockEntity;
import io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.multiblock.ConstructAssemblyArray;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fml.common.Mod;

import java.util.*;
import static net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.*;

@Mod.EventBusSubscriber(modid = TheKerllos.MODID)
public final class ConstructGrid {
    private static final int LIMIT = 128, RATE = 50;
    private static final Direction[] SIDES = Direction.values();
    private static final Map<ServerLevel, ConstructGrid> LEVELS = new IdentityHashMap<>();
    private final Set<BlockPos> wires = new HashSet<>();
    private final List<Network> nets = new ArrayList<>();
    private final Set<Long> borders = new HashSet<>();
    private boolean dirty;

    static void track(ServerLevel level, BlockPos pos, boolean add) {
        var grid = add ? LEVELS.computeIfAbsent(level, k -> new ConstructGrid()) : LEVELS.get(level);
        if (grid == null) return;
        if (add) grid.wires.add(pos); else grid.wires.remove(pos);
        grid.dirty = true;
    }

    static void dirty(ServerLevel level) {
        var grid = LEVELS.get(level);
        if (grid != null) grid.dirty = true;
    }

    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel server) LEVELS.remove(server);
    }

    // 邻区块可能只加载端点，没有粉线实体触发注册。
    @SubscribeEvent public static void chunk(ChunkEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel server) {
            long key = event.getChunk().getPos().toLong();
            server.getServer().execute(() -> {
                var grid = LEVELS.get(server);
                if (grid != null && grid.borders.contains(key)) grid.dirty = true;
            });
        }
    }
    @SubscribeEvent public static void end(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) return;
        var grid = LEVELS.get(level);
        if (grid == null) return;
        if (grid.dirty) grid.rebuild(level);
        for (var net : grid.nets) net.run(level);
    }

    static boolean fits(Level l, BlockPos start) {
        var seen = new HashSet<BlockPos>();
        var queue = new ArrayDeque<BlockPos>();
        queue.add(start);
        seen.add(start);
        while (!queue.isEmpty()) {
            var p = queue.remove();
            for (var d : Direction.Plane.HORIZONTAL) {
                var q = ConstructLine.link(l,p,d);
                if (q != null && seen.add(q)) {
                    if (seen.size() > LIMIT) return false;
                    queue.add(q);
                }
            }
        }
        return true;
    }

    private void rebuild(ServerLevel l) {
        dirty = false;
        nets.clear();
        borders.clear();
        var pending = new HashSet<>(wires);
        var queue = new ArrayDeque<BlockPos>();
        for (var start : wires) {
            if (!pending.remove(start) || !l.hasChunkAt(start)) continue;
            var net = new Network();
            queue.add(start);
            while (!queue.isEmpty()) {
                var p = queue.remove();
                var links = new ArrayList<BlockPos>(4);
                net.graph.put(p, links);
                for (var dir : SIDES) {
                    var q = p.relative(dir);
                    if (!l.hasChunkAt(q)) {
                        borders.add(ChunkPos.asLong(q));
                        continue;
                    }
                    if (ConstructLine.endpoint(l.getBlockState(q).getBlock())) net.ends.putIfAbsent(q,p);
                    if (dir.getAxis().isVertical()) continue;
                    var next = ConstructLine.link(l,p,dir);
                    if (next == null || !wires.contains(next)) continue;
                    links.add(next);
                    if (pending.remove(next)) queue.add(next);
                }
            }
            if (net.graph.size() <= LIMIT && net.ends.size() > 1) nets.add(net);
        }
    }

    private static class Layout {
        static final List<BlockPos> PORTS = ConstructAssemblyArray.parts().stream()
                .filter(ConstructAssemblyArray::allowsPort)
                .map(ConstructAssemblyArray.Part::offset).toList();
        static final List<BlockPos> CORES = ConstructAssemblyArray.parts().stream()
                .filter(p -> p.state().is(TheKerllos.CONSTRUCT_ASSEMBLY_CORE.get()))
                .map(ConstructAssemblyArray.Part::offset).toList();
    }

    private static class Network {
        final Map<BlockPos,List<BlockPos>> graph = new HashMap<>();
        final Map<BlockPos,BlockPos> ends = new LinkedHashMap<>();
        final List<BlockEntity> outputs = new ArrayList<>(), sources = new ArrayList<>(), tanks = new ArrayList<>(), sinks = new ArrayList<>();
        final Map<BlockPos,List<CoreEntity>> banks = new HashMap<>();
        final Set<BlockPos> receiving = new HashSet<>();
        final Map<Route,List<BlockPos>> routes = new HashMap<>();
        int cursor;

        private boolean bank(ServerLevel l, Node node) {
            if (node.center == null || !l.hasChunkAt(node.center)
                    || !l.getBlockState(node.center).is(TheKerllos.CONSTRUCT_ASSEMBLY_TABLE.get())) {
                node.center = null;
                for (var offset : Layout.PORTS) {
                    var p = node.getBlockPos().subtract(offset);
                    if (l.hasChunkAt(p) && l.getBlockState(p).is(TheKerllos.CONSTRUCT_ASSEMBLY_TABLE.get())
                            && ConstructAssemblyArray.formed(l,p)) {
                        node.center = p;
                        break;
                    }
                }
            }
            if (node.center == null) return false;
            var cores = banks.get(node.center);
            if (cores == null) {
                cores = new ArrayList<>(8);
                banks.put(node.center, cores);
                if (!ConstructAssemblyArray.formed(l,node.center)) return false;
                for (var off : Layout.CORES)
                    if (l.getBlockEntity(node.center.offset(off)) instanceof CoreEntity core) cores.add(core);
            }
            return cores.size() == 8;
        }

        void run(ServerLevel l) {
            // 网络重建也沿用世界刻，避免储罐换档时从第一个目标重新分配。
            cursor = (int)(l.getGameTime() & 0x3fffffff);
            sources.clear();
            outputs.clear();
            tanks.clear();
            sinks.clear();
            banks.clear();
            receiving.clear();
            for (var pos : ends.keySet()) {
                if (!l.hasChunkAt(pos)) continue;
                var be = l.getBlockEntity(pos);
                if (be instanceof DissociatorBlockEntity) sources.add(be);
                else if (be instanceof ConstructionTankBlock.Tank) tanks.add(be);
                else if (be instanceof CoreEntity || be instanceof EtchingTableBlock.TableEntity) sinks.add(be);
                else if (be instanceof Node n && n.getBlockState().getBlock() instanceof Port && bank(l,n)) {
                    if (n.getBlockState().getValue(Port.OUTPUT)) outputs.add(n);
                    else {
                        receiving.add(n.center);
                        sinks.add(n);
                    }
                }
            }
            for (var output : outputs) {
                var n = (Node)output;
                for (var core : banks.get(n.center)) if (sinks.contains(core)) {
                    receiving.add(n.center);
                    break;
                }
            }
            int left = move(l,sources,sinks,RATE);
            left = move(l,outputs,sinks,left);
            left = move(l,tanks,sinks,left);
            left = move(l,sources,tanks,left);
            move(l,outputs,tanks,left);
        }

        private int move(ServerLevel l, List<BlockEntity> from, List<BlockEntity> to, int left) {
            if (to.isEmpty()) return left;
            for (int i=0; i<from.size() && left>0; ++i) {
                var src = from.get((cursor+i)%from.size());
                // 同阵输入和输出接在同一网络时，禁止经储罐回流，仍可对外供给其他负载。
                if (to == tanks && src instanceof Node n && receiving.contains(n.center)) continue;
                if (src instanceof DissociatorBlockEntity machine && machine.stored()==0
                        || src instanceof ConstructionTankBlock.Tank tank && tank.amount()==0) continue;
                for (int j=0; j<to.size() && left>0; ++j) {
                    var dst = to.get((cursor+j)%to.size());
                    if (src instanceof Node n && (dst instanceof Node other && n.center.equals(other.center)
                            || banks.get(n.center).contains(dst))) continue;
                    int moved = transfer(src,dst,left);
                    if (moved == 0) continue;
                    left -= moved;
                    if (src instanceof Node n) n.glow(l);
                    if (dst instanceof Node n) n.glow(l);
                    pulse(l,src.getBlockPos(),dst.getBlockPos());
                }
            }
            return left;
        }

        private IFluidHandler handler(BlockEntity be, boolean output) {
            if (be instanceof Node n) {
                CoreEntity best = null;
                for (var core : banks.get(n.center)) {
                    if (best == null || (output ? core.available()>best.available() : core.amount()<best.amount()))
                        best = core;
                }
                return best;
            }
            if (be instanceof IFluidHandler h) return h;
            return be.getCapability(ForgeCapabilities.FLUID_HANDLER).resolve().orElse(null);
        }

        // 端点均为本模组同步处理器，先模拟供给，按实际接收量扣款。
        private int transfer(BlockEntity src, BlockEntity dst, int limit) {
            int total = 0;
            do {
                var out = handler(src,true);
                if (out == null) break;
                var offer = out.drain(limit-total,SIMULATE);
                if (offer.isEmpty() || offer.getFluid() != ManaFluids.CONSTRUCT.source.get()) break;
                int accepted;
                if (dst instanceof EtchingTableBlock.TableEntity table)
                    accepted = table.injectMana(ManaAttribute.MANA3,offer.getAmount());
                else {
                    var in = handler(dst,false);
                    if (in == null || in == out) break;
                    accepted = in.fill(offer,EXECUTE);
                }
                if (accepted <= 0) break;
                out.drain(accepted,EXECUTE);
                total += accepted;
            } while (total < limit && (src instanceof Node || dst instanceof Node));
            return total;
        }

        record Route(BlockPos start, BlockPos end) {}
        private List<BlockPos> path(Route r) {
            var parent = new HashMap<BlockPos,BlockPos>();
            var queue = new ArrayDeque<BlockPos>();
            queue.add(r.start);
            parent.put(r.start,null);
            while (!queue.isEmpty()) {
                var p = queue.remove();
                if (p.equals(r.end)) break;
                for (var q : graph.get(p)) if (!parent.containsKey(q)) {
                    parent.put(q,p);
                    queue.add(q);
                }
            }
            var result = new ArrayList<BlockPos>();
            for (var p=r.end; p!=null; p=parent.get(p)) result.add(p);
            Collections.reverse(result);
            return result;
        }

        private void pulse(ServerLevel l, BlockPos a, BlockPos b) {
            var path = routes.computeIfAbsent(new Route(ends.get(a),ends.get(b)),this::path);
            // 四格一周期。相邻中心的水平距离为一格，台阶另计一格立面。
            int distance = 0;
            for (int i=0; i<path.size(); i++) {
                var p = path.get(i);
                if (i > 0) distance = (distance + 1 + Math.abs(p.getY()-path.get(i-1).getY())) & 3;
                int in = side(p,i==0 ? a : path.get(i-1));
                int out = side(p,i+1==path.size() ? b : path.get(i+1));
                if (l.getBlockEntity(p) instanceof Node n && n.needsPulse(in,out,distance,l.getGameTime()))
                    l.blockEvent(p,TheKerllos.REDGLOW_LINE.get(),1+distance,in | (out << 3));
            }
        }
        private static int side(BlockPos p, BlockPos q) {
            if (p.getX()==q.getX() && p.getZ()==q.getZ()) return q.getY()>p.getY() ? 1 : 0;
            return Direction.getNearest(q.getX()-p.getX(),0,q.getZ()-p.getZ()).ordinal();
        }
    }
}
