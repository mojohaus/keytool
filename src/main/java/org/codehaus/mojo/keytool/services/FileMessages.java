package org.codehaus.mojo.keytool.services;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.AccessDeniedException;
import java.nio.file.DirectoryNotEmptyException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.NoSuchFileException;
import java.nio.file.NotDirectoryException;
import java.nio.file.Path;

import org.apache.maven.plugin.MojoExecutionException;

/**
 * Messages for failures that involve a file. For internal use by the plugin.
 */
public final class FileMessages {

    private FileMessages() {}

    /**
     * Converts a {@code File} parameter once, keeping {@code null}.
     *
     * @param file the parameter value, may be {@code null}
     * @return the path of the file, or {@code null}
     * @throws MojoExecutionException if the value is not a valid path
     */
    static Path toPath(final File file) throws MojoExecutionException {
        try {
            return file == null ? null : file.toPath();
        } catch (InvalidPathException e) {
            throw new MojoExecutionException("Invalid path: " + file, e);
        }
    }

    /**
     * Describes a failure for the user: the file and the reason when a {@link FileSystemException} is the failure or
     * its cause, otherwise the message of the failure.
     *
     * @param e the failure
     * @return the message to show
     */
    public static String describe(Throwable e) {
        FileSystemException fse = fileSystemException(e);
        return fse == null ? e.getMessage() : describe(fse);
    }

    /**
     * Appends the file and the reason to a fixed message when a {@link FileSystemException} is the failure or its
     * cause; otherwise returns the message unchanged.
     *
     * @param message the fixed message
     * @param e the failure
     * @return the message to show
     */
    public static String detail(String message, Throwable e) {
        FileSystemException fse = fileSystemException(e);
        return fse == null ? message : message + ": " + describe(fse);
    }

    /**
     * Opens a file for reading, naming the file when it is a directory.
     *
     * @param file the file
     * @return the stream
     * @throws IOException if the file cannot be opened
     */
    static InputStream openInput(Path file) throws IOException {
        if (Files.isDirectory(file)) {
            throw new IsDirectoryException(file.toString());
        }
        return Files.newInputStream(file);
    }

    private static FileSystemException fileSystemException(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof FileSystemException) {
                return (FileSystemException) t;
            }
            if (t.getCause() == t) {
                break;
            }
        }
        return null;
    }

    private static String describe(FileSystemException e) {
        String file = e.getFile();
        String reason = e.getReason();
        if (e instanceof IsDirectoryException) {
            return file + " is a directory";
        } else if (e instanceof NoSuchFileException) {
            return "No such file: " + file;
        } else if (e instanceof AccessDeniedException) {
            return "Access denied: " + file;
        } else if (e instanceof FileAlreadyExistsException) {
            return "File already exists: " + file;
        } else if (e instanceof NotDirectoryException) {
            return "Not a directory: " + file;
        } else if (e instanceof DirectoryNotEmptyException) {
            return "Directory not empty: " + file;
        }
        return reason == null ? String.valueOf(file) : file + ": " + reason;
    }

    private static final class IsDirectoryException extends FileSystemException {
        private static final long serialVersionUID = 1L;

        IsDirectoryException(String file) {
            super(file);
        }
    }
}
