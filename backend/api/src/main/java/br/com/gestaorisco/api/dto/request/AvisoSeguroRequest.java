package br.com.gestaorisco.api.dto.request;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Aviso de "estou seguro". Tudo é opcional: o morador pode só apertar o botão.
 * A cidade vem da área de risco; sem área, do codigoIbge (a cidade do morador).
 * alertaId liga o aviso ao alerta que ele respondeu.
 */
public record AvisoSeguroRequest(

        @Size(max = 500, message = "Mensagem deve ter no máximo 500 caracteres")
        String mensagem,

        @Positive
        Integer areaRiscoId,

        @Pattern(regexp = "\\d{7}", message = "Código IBGE deve conter 7 dígitos")
        String codigoIbge,

        @Positive
        Integer alertaId) {
}
