package md.mono_bank.document.dto;



public record PdfFile(
        String filename,
        byte[] content) {
}
