package contagem;

import java.util.Locale;

public class SerialCPU {

    // Para cada caractere: ele em minúscula se fizer parte de uma palavra
    // (letra, número ou apóstrofo), ou 0 se for separador. Usada também pela GPU.
    static final char[] TABELA = new char[Character.MAX_VALUE + 1];

    static {
        for (int c = 0; c <= Character.MAX_VALUE; c++) {
            int tipo = Character.getType(c);
            boolean numero = tipo == Character.DECIMAL_DIGIT_NUMBER || tipo == Character.LETTER_NUMBER
                    || tipo == Character.OTHER_NUMBER;
            if (Character.isLetter(c) || numero || c == '\'') {
                TABELA[c] = (char) Character.toLowerCase(c);
            }
        }
    }

    /** A palavra procurada já passada pela tabela. */
    static char[] alvo(String palavra) {
        char[] alvo = palavra.toLowerCase(Locale.ROOT).toCharArray();
        for (int i = 0; i < alvo.length; i++) {
            alvo[i] = TABELA[alvo[i]];
        }
        return alvo;
    }

    public static long contar(String texto, String palavra) {
        char[] alvo = alvo(palavra);
        long ocorrencias = 0;
        int j = 0;           // quantos caracteres da palavra atual bateram com o alvo
        boolean bate = true; // a palavra atual ainda pode ser o alvo
        for (int i = 0; i <= texto.length(); i++) {
            char c = i < texto.length() ? TABELA[texto.charAt(i)] : 0;
            if (c == 0) { // fim de palavra
                if (bate && j == alvo.length) {
                    ocorrencias++;
                }
                j = 0;
                bate = true;
            } else if (bate && j < alvo.length && c == alvo[j]) {
                j++;
            } else {
                bate = false;
            }
        }
        return ocorrencias;
    }
}
