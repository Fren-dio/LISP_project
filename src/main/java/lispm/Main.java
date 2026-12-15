package lispm;

import lispm.repl.Repl;

import java.nio.file.Files;
import java.nio.file.Path;

public class Main {
    public static void main(String[] args) throws Exception {
        if (args.length >= 1) {
            String source = Files.readString(Path.of(args[0]));
            new Repl().runSource(source);
        } else {
            new Repl().run();
        }
    }
}