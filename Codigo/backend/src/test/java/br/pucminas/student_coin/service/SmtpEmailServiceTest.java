package br.pucminas.student_coin.service;

import jakarta.mail.*;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.Properties;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SmtpEmailServiceTest {
    @Mock JavaMailSender mailSender;
    @InjectMocks SmtpEmailService service;
    MimeMessage message;
    @BeforeEach void preparar() {
        message = new MimeMessage(Session.getInstance(new Properties()));
        when(mailSender.createMimeMessage()).thenReturn(message);
        ReflectionTestUtils.setField(service, "senderEmail", "origem@example.test");
    }
    private void conferirCabecalhos() throws Exception {
        assertEquals("origem@example.test", message.getFrom()[0].toString());
        assertEquals("destino@example.test", message.getAllRecipients()[0].toString());
        assertEquals("Confirmação", message.getSubject());
    }
    @Test void enviaHtmlSimplesComUtf8SemMultipart() throws Exception {
        service.enviarEmailSimples("destino@example.test", "Confirmação", "<p>Olá ação</p>");
        verify(mailSender).send(message); message.saveChanges(); conferirCabecalhos();
        assertTrue(message.isMimeType("text/html"));
        assertTrue(message.getContentType().toUpperCase().contains("UTF-8"));
        assertEquals("<p>Olá ação</p>", message.getContent());
    }
    @Test void enviaMultipartComPngInlineSemAlterarHtml() throws Exception {
        byte[] png = new QrCodeService().generateQRCodeImage("CUPOM123", 250, 250);
        service.enviarEmailComQrCode("destino@example.test", "Confirmação", "<p>Olá ação</p>", png);
        verify(mailSender).send(message); message.saveChanges(); conferirCabecalhos();
        assertTrue(message.isMimeType("multipart/*"));
        assertEquals("<p>Olá ação</p>", encontrar(message, "text/html").getContent());
        Part imagem = encontrar(message, "image/png");
        assertArrayEquals(png, imagem.getInputStream().readAllBytes());
        assertEquals("<qrCodeImage>", imagem.getHeader("Content-ID")[0]);
        assertEquals(Part.INLINE, imagem.getDisposition());
    }
    private Part encontrar(Part part, String tipo) throws Exception {
        if (part.isMimeType(tipo)) return part;
        if (part.isMimeType("multipart/*")) {
            Multipart multi = (Multipart) part.getContent();
            for (int i=0; i<multi.getCount(); i++) {
                Part encontrado = encontrar(multi.getBodyPart(i), tipo);
                if (encontrado != null) return encontrado;
            }
        }
        return null;
    }
    @Test void falhaNoEnvioSimplesContinuaSemPropagarExcecao() {
        doThrow(new MailSendException("falha simulada")).when(mailSender).send(message);
        assertDoesNotThrow(() -> service.enviarEmailSimples("destino@example.test", "Confirmação", "<p>Olá</p>"));
        verify(mailSender, times(1)).send(message);
    }
    @Test void falhaNoEnvioComQrContinuaSemPropagarExcecao() {
        doThrow(new MailSendException("falha simulada")).when(mailSender).send(message);
        assertDoesNotThrow(() -> service.enviarEmailComQrCode("destino@example.test", "Confirmação", "<p>Olá</p>", new byte[]{1,2,3}));
        verify(mailSender, times(1)).send(message);
    }
}
