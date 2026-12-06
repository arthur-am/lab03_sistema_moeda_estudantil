package br.pucminas.student_coin.service;

import br.pucminas.student_coin.model.*;
import br.pucminas.student_coin.repository.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import java.util.Optional;
import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import com.google.zxing.*;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NegocioServiceResgateTest {
    @Mock ProfessorRepository professorRepository;
    @Mock AlunoRepository alunoRepository;
    @Mock TransacaoRepository transacaoRepository;
    @Mock VantagemRepository vantagemRepository;
    @Mock CupomRepository cupomRepository;
    @Spy QrCodeService qrCodeService = new QrCodeService();
    @Mock EmailService emailService;
    @InjectMocks NegocioService service;
    Aluno aluno;
    Vantagem vantagem;

    private void preparar(double saldo, String foto) {
        aluno = new Aluno(); aluno.setId(10L); aluno.setNome("Ana");
        aluno.setEmail("ana@example.test"); aluno.setSaldoMoedas(saldo);
        EmpresaParceira empresa = new EmpresaParceira(); empresa.setId(20L);
        empresa.setNome("Livraria"); empresa.setEmail("loja@example.test");
        vantagem = new Vantagem(); vantagem.setId(30L); vantagem.setNome("Livro");
        vantagem.setEmpresaParceira(empresa); vantagem.setCustoMoedas(40); vantagem.setUrlFoto(foto);
        when(alunoRepository.findById(10L)).thenReturn(Optional.of(aluno));
        when(vantagemRepository.findById(30L)).thenReturn(Optional.of(vantagem));
    }
    @ParameterizedTest @ValueSource(booleans = {true, false})
    void preservaSaldoTransacaoQrETextoDosDoisEmails(boolean comFoto) throws Exception {
        String foto = comFoto ? "https://example.test/livro.png" : null;
        preparar(100, foto);
        Cupom cupom = service.resgatarVantagem(10L, 30L);
        assertEquals(60, aluno.getSaldoMoedas());
        assertSame(aluno, cupom.getAluno()); assertSame(vantagem, cupom.getVantagem());
        assertTrue(cupom.getCodigo().matches("[A-F0-9]{8}"));
        ArgumentCaptor<Transacao> tx = ArgumentCaptor.forClass(Transacao.class);
        verify(transacaoRepository).save(tx.capture());
        assertEquals(10L, tx.getValue().getIdOrigem()); assertEquals(20L, tx.getValue().getIdDestino());
        assertEquals(40, tx.getValue().getValor()); assertEquals("Resgate: Livro", tx.getValue().getMotivo());
        assertEquals(Transacao.TipoTransacao.RESGATE, tx.getValue().getTipo());
        ArgumentCaptor<byte[]> png = ArgumentCaptor.forClass(byte[].class);
        String fotoEsperada = comFoto ? foto : "https://via.placeholder.com/600x300.png?text=Vantagem+Sem+Imagem";
        String htmlAluno = "<div style='font-family: sans-serif; max-width: 600px; margin: auto; border: 1px solid #ddd; padding: 20px;'>"
            + "<h2 style='color: #6200ea;'>Vantagem Resgatada com Sucesso!</h2><p>Olá Ana,</p>"
            + "<p>Você resgatou a vantagem <strong>'Livro'</strong> da empresa <strong>Livraria</strong>.</p><hr>"
            + "<div style='text-align: center;'><p>Apresente o código ou o QR Code abaixo no estabelecimento:</p>"
            + "<img src='" + fotoEsperada + "' alt='Imagem da Vantagem' style='max-width: 100%; height: auto; border-radius: 8px; margin-bottom: 20px;' />"
            + "<h1 style='font-size: 36px; letter-spacing: 4px; margin: 10px 0;'>" + cupom.getCodigo() + "</h1></div></div>";
        InOrder ordem = inOrder(alunoRepository, cupomRepository, transacaoRepository, emailService);
        ordem.verify(alunoRepository).save(aluno); ordem.verify(cupomRepository).save(cupom);
        ordem.verify(transacaoRepository).save(any(Transacao.class));
        ordem.verify(emailService).enviarEmailComQrCode(eq("ana@example.test"), eq("Seu Cupom StudentCoin - Livro"), eq(htmlAluno), png.capture());
        ordem.verify(emailService).enviarEmailSimples("loja@example.test", "Uma de suas vantagens foi resgatada!",
            "<h3>Nova Vantagem Resgatada!</h3><p>O aluno <strong>Ana</strong> resgatou a vantagem <strong>'Livro'</strong>.</p><p>Código para conferência: <strong>" + cupom.getCodigo() + "</strong></p>");
        var imagem = ImageIO.read(new ByteArrayInputStream(png.getValue()));
        assertEquals(250, imagem.getWidth()); assertEquals(250, imagem.getHeight());
        var lido = new MultiFormatReader().decode(new BinaryBitmap(new HybridBinarizer(new BufferedImageLuminanceSource(imagem))));
        assertEquals(cupom.getCodigo(), lido.getText());
    }
    @Test void saldoInsuficienteNaoDebitaNemRegistraOuNotifica() {
        preparar(39, null);
        assertEquals("Saldo insuficiente para resgatar esta vantagem.",
            assertThrows(RuntimeException.class, () -> service.resgatarVantagem(10L, 30L)).getMessage());
        assertEquals(39, aluno.getSaldoMoedas()); verify(alunoRepository, never()).save(any());
        verifyNoInteractions(cupomRepository, transacaoRepository, qrCodeService, emailService);
    }
    @Test void alunoAusenteNaoConsultaVantagemNemPersiste() {
        assertEquals("Aluno não encontrado!", assertThrows(RuntimeException.class,
            () -> service.resgatarVantagem(10L, 30L)).getMessage());
        verifyNoInteractions(vantagemRepository, cupomRepository, transacaoRepository, emailService);
    }
    @Test void falhaDeQrPreservaComportamentoAtualDeRetornarCupomDebitado() throws Exception {
        preparar(100, null);
        doThrow(new java.io.IOException("falha simulada")).when(qrCodeService).generateQRCodeImage(anyString(), eq(250), eq(250));
        Cupom cupom = assertDoesNotThrow(() -> service.resgatarVantagem(10L, 30L));
        assertEquals(60, aluno.getSaldoMoedas()); verify(cupomRepository).save(cupom);
        verify(transacaoRepository).save(any()); verifyNoInteractions(emailService);
    }
    @Test void falhaDeEmailPreservaRetornoSemReenviarOuDebitarNovamente() {
        preparar(100, null);
        doThrow(new IllegalStateException("falha simulada")).when(emailService).enviarEmailComQrCode(anyString(), anyString(), anyString(), any());
        Cupom cupom = assertDoesNotThrow(() -> service.resgatarVantagem(10L, 30L));
        assertEquals(60, aluno.getSaldoMoedas()); verify(cupomRepository).save(cupom);
        verify(emailService, never()).enviarEmailSimples(anyString(), anyString(), anyString());
        verify(alunoRepository, times(1)).save(aluno);
    }
}
