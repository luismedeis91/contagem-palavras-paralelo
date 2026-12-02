package contagem;

import static org.jocl.CL.*;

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

    // Cada work-item olha uma posição i do texto e verifica se a palavra começa ali.
    // No texto preparado, separadores valem 0 e o resto está em minúsculas.
    private static final String KERNEL = """
            __kernel void contar(__global const ushort *texto, const int n,
                                 __global const ushort *alvo, const int m,
                                 __global int *total) {
                int i = get_global_id(0);
                if (i + m > n) return;                      // a palavra não cabe a partir daqui
                if (i > 0 && texto[i - 1] != 0) return;     // não é início de palavra
                for (int j = 0; j < m; j++) {
                    if (texto[i + j] != alvo[j]) return;
                }
                if (i + m < n && texto[i + m] != 0) return; // a palavra do texto continua
                atomic_inc(total);
            }
            """;

    private static final cl_context contexto;
    private static final cl_command_queue fila;
    private static final cl_kernel kernel;
    private static final int unidades;

    // Preparação do OpenCL, feita uma única vez (fora da medição de tempo):
    // escolhe a GPU, cria contexto e fila e compila o kernel.
    static {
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
            throw new IllegalStateException("Nenhuma GPU com OpenCL encontrada");
        }

        int[] valor = new int[1];
        clGetDeviceInfo(gpu, CL_DEVICE_MAX_COMPUTE_UNITS, Sizeof.cl_uint, Pointer.to(valor), null);
        unidades = valor[0];

        cl_context_properties propriedades = new cl_context_properties();
        propriedades.addProperty(CL_CONTEXT_PLATFORM, plataforma);
        contexto = clCreateContext(propriedades, 1, new cl_device_id[]{gpu}, null, null, null);
        fila = clCreateCommandQueue(contexto, gpu, 0, null);
        cl_program programa = clCreateProgramWithSource(contexto, 1, new String[]{KERNEL}, null, null);
        clBuildProgram(programa, 0, null, null, null, null);
        kernel = clCreateKernel(programa, "contar", null);
    }

    public static Resultado contar(String nomeArquivo, String texto, String palavra) {
        String alvo = palavra.toLowerCase(Locale.ROOT);

        // medição: preparar o texto, copiar para a GPU, executar o kernel e ler o resultado
        long inicio = System.nanoTime();

        // mesma regra de palavra da versão serial: todo caractere que não é letra, número ou apóstrofo vira 0
        char[] dados = texto.replaceAll("[^\\p{L}\\p{N}']", "\0").toLowerCase(Locale.ROOT).toCharArray();
        char[] alvoDados = alvo.toCharArray();
        int[] total = {0};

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

        clEnqueueNDRangeKernel(fila, kernel, 1, null, new long[]{dados.length}, null, 0, null, null);
        clEnqueueReadBuffer(fila, bufTotal, CL_TRUE, 0, Sizeof.cl_int, Pointer.to(total), 0, null, null);

        long fim = System.nanoTime();

        clReleaseMemObject(bufTexto);
        clReleaseMemObject(bufAlvo);
        clReleaseMemObject(bufTotal);

        return new Resultado("ParallelGPU", nomeArquivo, palavra, total[0], (fim - inicio) / 1_000_000.0, unidades);
    }
}
