package contagem;

import java.util.Locale;

public class SerialCPU {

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

    /** a palavra procurada já passada pela tabela */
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
        int j = 0;
        boolean bate = true;
        for (int i = 0; i <= texto.length(); i++) {
            char c;
            if (i < texto.length()) {
                c = TABELA[texto.charAt(i)];
            } else {
                c = 0;
            }
            if (c == 0) {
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
