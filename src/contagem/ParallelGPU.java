package contagem;

import static org.jocl.CL.*;

import java.util.ArrayList;
import java.util.List;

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

    /** Sem limite: um work-item por caractere. */
    public static final int SEM_LIMITE = 0;

    // Cada work-item testa as posições id, id + W, id + 2W... (W = total de work-items).
    // A tabela diz, para cada caractere, ele em minúscula ou 0 se for separador.
    private static final String KERNEL = """
            __kernel void contar(__global const ushort *texto, const int n,
                                 __global const ushort *tabela,
                                 __global const ushort *alvo, const int m,
                                 __global int *total) {
                int passo = get_global_size(0);
                for (int i = get_global_id(0); i + m <= n; i += passo) {
                    if (i > 0 && tabela[texto[i - 1]] != 0) continue;     // não começa palavra
                    int j = 0;
                    while (j < m && tabela[texto[i + j]] == alvo[j]) j++;
                    if (j < m) continue;                                  // não bate
                    if (i + m < n && tabela[texto[i + m]] != 0) continue; // palavra maior
                    atomic_inc(total);
                }
            }
            """;

    private static cl_context contexto;
    private static cl_command_queue fila;
    private static cl_kernel kernel;
    private static cl_mem bufTabela;
    private static int unidades;
    private static long grupo;
    private static String nome;
    private static String erro;

    // Prepara o OpenCL uma vez; sem GPU, ParallelGPU fica indisponível.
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
                // sem GPU, tenta a próxima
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

        // a tabela vai para a GPU uma vez só
        bufTabela = clCreateBuffer(contexto, CL_MEM_READ_ONLY | CL_MEM_COPY_HOST_PTR,
                (long) Sizeof.cl_ushort * SerialCPU.TABELA.length, Pointer.to(SerialCPU.TABELA), null);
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

    /** De 1 por unidade de computação até a GPU cheia (×4 a cada passo), mais SEM_LIMITE. */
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

    public static long contar(String texto, String palavra, int workItems) {
        // o texto vai como está; a GPU consulta a tabela
        char[] dados = texto.toCharArray();
        char[] alvoDados = SerialCPU.alvo(palavra);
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
        clSetKernelArg(kernel, 2, Sizeof.cl_mem, Pointer.to(bufTabela));
        clSetKernelArg(kernel, 3, Sizeof.cl_mem, Pointer.to(bufAlvo));
        clSetKernelArg(kernel, 4, Sizeof.cl_int, Pointer.to(new int[]{alvoDados.length}));
        clSetKernelArg(kernel, 5, Sizeof.cl_mem, Pointer.to(bufTotal));

        clEnqueueNDRangeKernel(fila, kernel, 1, null, new long[]{global}, null, 0, null, null);
        clEnqueueReadBuffer(fila, bufTotal, CL_TRUE, 0, Sizeof.cl_int, Pointer.to(total), 0, null, null);

        clReleaseMemObject(bufTexto);
        clReleaseMemObject(bufAlvo);
        clReleaseMemObject(bufTotal);

        return total[0];
    }
}
