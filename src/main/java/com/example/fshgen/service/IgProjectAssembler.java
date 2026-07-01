package com.example.fshgen.service;

import com.example.fshgen.model.GeneratedFile;
import com.example.fshgen.model.IgProject;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Packages a generated {@link IgProject} into a downloadable ZIP archive that mirrors the
 * project directory layout.
 */
@Service
public class IgProjectAssembler {

    public byte[] zip(IgProject project) {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(baos)) {
            for (GeneratedFile file : project.getFiles()) {
                ZipEntry entry = new ZipEntry(file.path());
                zos.putNextEntry(entry);
                zos.write(file.content().getBytes(StandardCharsets.UTF_8));
                zos.closeEntry();
            }
        } catch (IOException ex) {
            throw new UncheckedIOException("Failed to assemble IG project ZIP", ex);
        }
        return baos.toByteArray();
    }
}
