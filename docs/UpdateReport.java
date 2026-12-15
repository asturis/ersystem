import java.nio.file.Files;
import java.nio.file.Path;
import javax.swing.JOptionPane;

/** Local report utility. Only the PDF and the repository field in the source are updated. */
class UpdateReport {
    public static void main(String[] args) throws Exception {
        String url = args.length == 0 ? JOptionPane.showInputDialog("Paste the GitHub project URL for the final page") : args[0];
        if (url == null || url.isBlank()) return;
        url = url.strip().replaceFirst("/$", "").replaceFirst("\\.git$", "");
        if (!url.matches("https://github[.]com/[A-Za-z0-9-]+/[A-Za-z0-9_.-]+"))
            throw new IllegalArgumentException("Expected a GitHub project URL without a branch or file path.");
        String configured = System.getenv("TYPST");
        var compiler = configured != null && Files.isRegularFile(Path.of(configured)) ? configured : "typst";
        var source = Path.of("docs/paper/main.typ");
        String output = args.length > 1 ? args[1] : "docs/ERSystem.pdf";
        var process = new ProcessBuilder(compiler, "compile", "--root", "docs", "--input",
                "repository=" + url, source.toString(), output).inheritIO().start();
        if (process.waitFor() != 0) throw new IllegalStateException("Could not compile report.");
        if (args.length == 0) {
            String content = Files.readString(source).replaceFirst("default: \"[^\"]*\"", "default: \"" + url + "\"");
            Files.writeString(source, content);
            JOptionPane.showMessageDialog(null, "Updated " + output + " and " + source);
        }
    }
}
