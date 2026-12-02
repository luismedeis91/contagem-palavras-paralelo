package contagem;

import static org.jocl.CL.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.jocl.CL;
import org.jocl.CLException;
import org.jocl.Pointer;
import org.jocl.Sizeof;
import org.jocl.cl_command_queue;
import org.jocl.cl_context;
import org.jocl.cl_context_properties;
import org.jocl.cl_device_id;
import org.jocl.cl_kernel;
import org.jocl.cl_mem;
import org.jocl.cl_platform_id;
import org.jocl.cl_program;

public class ParallelGPU {

    /** Valor de work-items que significa "sem limite": um work-item por caractere do texto. */
    public static final int SEM_LIMITE = 0;

    // Cada work-item começa na posição get_global_id(0) e avança de W em W (W = total de work-items),
    // verificando em cada posição i se a palavra começa ali.
    // Com W = tamanho do texto, cada work-item verifica uma única posição.
    // No texto preparado, separadores valem 0 e o resto está em minúsculas.
    private static final String KERNEL = """
            __kernel void contar(__global const ushort *texto, const int n,
                                 __global const ushort *alvo, const int m,
                                 __global int *total) {
                int passo = get_global_size(0);
                for (int i = get_global_id(0); i + m <= n; i += passo) {
                    if (i > 0 && texto[i - 1] != 0) continue;     // não é início de palavra
                    int j = 0;
                    while (j < m && texto[i + j] == alvo[j]) j++;
                    if (j < m) continue;                          // letras diferentes
                    if (i + m < n && texto[i + m] != 0) continue; // a palavra do texto continua
                    atomic_inc(total);
                }
            }
            """;

    private static cl_context contexto;
    private static cl_command_queue fila;
    private static cl_kernel kernel;
    private static int unidades;
    private static long grupo;
    private static String nome;
    private static String erro;

    // Preparação do OpenCL, feita uma única vez (fora da medição de tempo).
    // Se não houver GPU com OpenCL, a versão GPU fica indisponível em vez de derrubar o programa.
    static {
        try {
            iniciar();
        } catch (RuntimeException | LinkageError e) {
            erro = e.toString();
        }
    }

    private static void iniciar() {
        CL.setExceptionsEnabled(true);
        cl_platform_id plataforma = null;
        cl_device_id gpu = null;
        int[] quantidade = new int[1];
        clGetPlatformIDs(0, null, quantidade);
        cl_platform_id[] plataformas = new cl_platform_id[quantidade[0]];
        clGetPlatformIDs(plataformas.length, plataformas, null);
        for (cl_platform_id p : plataformas) {
            try {
                cl_device_id[] dispositivos = new cl_device_id[1];
                clGetDeviceIDs(p, CL_DEVICE_TYPE_GPU, 1, dispositivos, null);
                plataforma = p;
                gpu = dispositivos[0];
                break;
            } catch (CLException e) {
                // esta plataforma não tem GPU, tenta a próxima
            }
        }
        if (gpu == null) {
            throw new IllegalStateException("nenhuma GPU com OpenCL encontrada");
        }

        int[] valorInt = new int[1];
        clGetDeviceInfo(gpu, CL_DEVICE_MAX_COMPUTE_UNITS, Sizeof.cl_uint, Pointer.to(valorInt), null);
        unidades = valorInt[0];

        long[] valorLong = new long[1];
        clGetDeviceInfo(gpu, CL_DEVICE_MAX_WORK_GROUP_SIZE, Sizeof.size_t, Pointer.to(valorLong), null);
        grupo = valorLong[0];

        clGetDeviceInfo(gpu, CL_DEVICE_NAME, 0, null, valorLong);
        byte[] bytesNome = new byte[(int) valorLong[0]];
        clGetDeviceInfo(gpu, CL_DEVICE_NAME, bytesNome.length, Pointer.to(bytesNome), null);
        nome = new String(bytesNome).replace("\0", "").trim();

        cl_context_properties propriedades = new cl_context_properties();
        propriedades.addProperty(CL_CONTEXT_PLATFORM, plataforma);
        contexto = clCreateContext(propriedades, 1, new cl_device_id[]{gpu}, null, null, null);
        fila = clCreateCommandQueue(contexto, gpu, 0, null);
        cl_program programa = clCreateProgramWithSource(contexto, 1, new String[]{KERNEL}, null, null);
        clBuildProgram(programa, 0, null, null, null, null);
        kernel = clCreateKernel(programa, "contar", null);
    }

    public static boolean disponivel() {
        return erro == null;
    }

    public static String erro() {
        return erro;
    }

    public static String nome() {
        return nome;
    }

    /**
     * Quantidades de work-items a testar, calculadas a partir da GPU encontrada:
     * de uma por unidade de computação até a GPU cheia (unidades × tamanho máximo do grupo),
     * multiplicando por 4, e por último SEM_LIMITE.
     */
    public static int[] workItems() {
        if (!disponivel()) {
            return new int[0];
        }
        long cheia = Math.min((long) unidades * grupo, Integer.MAX_VALUE);
        List<Integer> lista = new ArrayList<>();
        for (long w = unidades; w < cheia; w *= 4) {
            lista.add((int) w);
        }
        lista.add((int) cheia);
        lista.add(SEM_LIMITE);
        return lista.stream().mapToInt(Integer::intValue).toArray();
    }

    public static Resultado contar(String texto, String palavra, int workItems) {
        String alvo = palavra.toLowerCase(Locale.ROOT);

        // medição: preparar o texto, copiar para a GPU, executar o kernel e ler o resultado
        long inicio = System.nanoTime();

        // mesma regra de palavra da versão serial: todo caractere que não é letra, número ou apóstrofo vira 0
        char[] dados = texto.replaceAll("[^\\p{L}\\p{N}']", "\0").toLowerCase(Locale.ROOT).toCharArray();
        char[] alvoDados = alvo.toCharArray();
        int[] total = {0};
        long global = workItems == SEM_LIMITE ? dados.length : workItems;

        cl_mem bufTexto = clCreateBuffer(contexto, CL_MEM_READ_ONLY | CL_MEM_COPY_HOST_PTR,
                (long) Sizeof.cl_ushort * dados.length, Pointer.to(dados), null);
        cl_mem bufAlvo = clCreateBuffer(contexto, CL_MEM_READ_ONLY | CL_MEM_COPY_HOST_PTR,
                (long) Sizeof.cl_ushort * alvoDados.length, Pointer.to(alvoDados), null);
        cl_mem bufTotal = clCreateBuffer(contexto, CL_MEM_READ_WRITE | CL_MEM_COPY_HOST_PTR,
                Sizeof.cl_int, Pointer.to(total), null);

        clSetKernelArg(kernel, 0, Sizeof.cl_mem, Pointer.to(bufTexto));
        clSetKernelArg(kernel, 1, Sizeof.cl_int, Pointer.to(new int[]{dados.length}));
        clSetKernelArg(kernel, 2, Sizeof.cl_mem, Pointer.to(bufAlvo));
        clSetKernelArg(kernel, 3, Sizeof.cl_int, Pointer.to(new int[]{alvoDados.length}));
        clSetKernelArg(kernel, 4, Sizeof.cl_mem, Pointer.to(bufTotal));

        clEnqueueNDRangeKernel(fila, kernel, 1, null, new long[]{global}, null, 0, null, null);
        clEnqueueReadBuffer(fila, bufTotal, CL_TRUE, 0, Sizeof.cl_int, Pointer.to(total), 0, null, null);

        long fim = System.nanoTime();

        clReleaseMemObject(bufTexto);
        clReleaseMemObject(bufAlvo);
        clReleaseMemObject(bufTotal);

        return new Resultado(total[0], (fim - inicio) / 1_000_000.0);
    }
}
