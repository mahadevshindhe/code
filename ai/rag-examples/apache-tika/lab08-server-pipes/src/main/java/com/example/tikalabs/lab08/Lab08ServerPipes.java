package com.example.tikalabs.lab08;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.stream.Stream;

import com.example.tikalabs.common.Fixtures;
import com.example.tikalabs.common.ForkClasspath;

public final class Lab08ServerPipes {

    private Lab08ServerPipes() {
    }

    static void writeInputs(Path input) throws IOException {
        Files.createDirectories(input);
        Files.write(input.resolve("report.docx"), Fixtures.docx());
        Files.write(input.resolve("numbers.pdf"), Fixtures.pdf("Net income: 1234"));
        Files.write(input.resolve("broken.pdf"), Fixtures.corruptPdf());
    }

    public static void main(String[] args) throws Exception {
        ForkClasspath.fixForExecJava();
        System.out.println("== tika-server over HTTP");
        try (LocalTikaServer server = new LocalTikaServer()) {
            TikaServerClient client = new TikaServerClient(server.baseUri());
            System.out.println("version: " + client.version());
            System.out.println("detect:  " + client.detect(Fixtures.pdf("x"), "notes.txt"));
            System.out.println("markdown:\n" + client.content(Fixtures.html(), "md").strip());
            byte[] zip = Fixtures.zip(Map.of("numbers.pdf", Fixtures.pdf("Net income: 1234")));
            System.out.println("rmeta:   " + client.recursive(zip).length() + " characters of JSON");
        }

        System.out.println("\n== tika-pipes: fetch, parse in a fork, emit");
        Path work = Files.createTempDirectory("lab08");
        writeInputs(work.resolve("in"));
        PipesIngest.run(work.resolve("in"), work.resolve("out"))
                .forEach((name, result) -> System.out.println(name + " -> " + result.status()));
        try (Stream<Path> files = Files.list(work.resolve("out"))) {
            files.filter(Files::isRegularFile).sorted().forEach(f -> System.out.println("wrote " + f));
        }
    }
}
