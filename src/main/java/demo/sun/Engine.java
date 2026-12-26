package demo.sun;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import java.lang.management.ManagementFactory;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import uk.ac.manchester.tornado.api.TornadoExecutionPlan;
import uk.ac.manchester.tornado.api.common.TornadoDevice;

/** What is under the hood, for the page: which GPU, how busy it is, how long each kernel takes, and what the JVM does. */
@Singleton
public class Engine {

    /** @param load of the whole GPU, also from other programs, in percent, or -1 if nobody tells @param memory of it in use, in bytes, or -1 */
    record Gpu(String name, String backend, int cores, int load, long memory) {
    }

    /** @param cpu percent of all cores together, that this program uses */
    record Jvm(String version, double cpu, int cores, long heap, long pauses, int threads) {
    }

    record Tech(Gpu gpu, Jvm jvm, double picture, Map<String, Double> steps, long copied, int orbits, Map<String, String> versions, Voice.Work voice, String music) {
    }

    private static final Pattern LOAD = Pattern.compile("\"Device Utilization %\"=(\\d+)");
    private static final Pattern MEMORY = Pattern.compile("\"In use system memory\"=(\\d+)");
    private static final Pattern CORES = Pattern.compile("\"gpu-core-count\" = (\\d+)");
    private static final boolean MAC = System.getProperty("os.name").startsWith("Mac");

    @Inject
    Space space;
    @Inject
    Voice voice;
    @Inject
    Music music;

    private final Map<String, String> versions = versions();
    private Gpu gpu;
    private long asked;

    private static Map<String, String> versions() {
        try {
            var all = new java.util.TreeMap<String, String>();
            for (String line : Worlds.lines("versions.properties")) {
                all.put(line.split("=")[0], line.split("=")[1].replace("-jdk22plus", ""));
            }
            return all;
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /** The operating system knows how busy the GPU is, and TornadoVM does not. */
    private synchronized Gpu gpu() throws Exception {
        if (gpu != null && System.nanoTime() - asked < 900_000_000L) {
            return gpu;
        }
        asked = System.nanoTime();
        if (gpu == null) {
            TornadoDevice device = space.borrow(TornadoExecutionPlan::getDefaultDevice);
            gpu = new Gpu(device.getPhysicalDevice().getDeviceName().strip(), device.getTornadoVMBackend().name(), 0, -1, -1);
        }
        try {
            if (MAC) {
                String said = ask("ioreg", "-r", "-d", "1", "-c", "IOAccelerator");
                gpu = new Gpu(gpu.name, gpu.backend, (int) find(CORES, said, 0), (int) find(LOAD, said, -1), find(MEMORY, said, -1));
            } else {
                String[] said = ask("nvidia-smi", "--query-gpu=utilization.gpu,memory.used", "--format=csv,noheader,nounits").lines().findFirst().orElse("").split(",");
                gpu = new Gpu(gpu.name, gpu.backend, 0, Integer.parseInt(said[0].strip()), Long.parseLong(said[1].strip()) << 20);
            }
        } catch (java.io.IOException | RuntimeException e) {
            gpu = new Gpu(gpu.name, gpu.backend, gpu.cores, -1, -1); // this computer has no such program
        }
        return gpu;
    }

    private static long find(Pattern what, String in, long otherwise) {
        var found = what.matcher(in);
        return found.find() ? Long.parseLong(found.group(1)) : otherwise;
    }

    private static String ask(String... command) throws Exception {
        var process = new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.DISCARD).start();
        var said = new String(process.getInputStream().readAllBytes());
        if (!process.waitFor(2, TimeUnit.SECONDS)) {
            process.destroy();
        }
        return said;
    }

    Tech now() throws Exception {
        var system = (com.sun.management.OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();
        long pauses = ManagementFactory.getGarbageCollectorMXBeans().stream().mapToLong(g -> Math.max(0, g.getCollectionTime())).sum();
        var jvm = new Jvm(Runtime.version().toString(), Math.max(0, system.getProcessCpuLoad()) * 100, system.getAvailableProcessors(), ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed(), pauses, Thread.activeCount());
        var meter = space.meter();
        return new Tech(gpu(), jvm, meter.picture(), meter.steps(), meter.copied(), space.solving(), versions, voice.work(), music.last());
    }
}
