package org.codehaus.mojo.keytool.services;

/*
 * Copyright MojoHaus and Contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License" );
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

import java.io.IOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.FileSystemException;
import java.nio.file.NoSuchFileException;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Checks the message shown for failures that carry a file.
 */
class FileMessagesTest {

    @Test
    void namesTheMissingFile() {
        assertEquals("No such file: /x/ks.jks", FileMessages.describe(new NoSuchFileException("/x/ks.jks")));
    }

    @Test
    void namesTheFileWhenAccessIsDenied() {
        assertEquals("Access denied: /x/ks.jks", FileMessages.describe(new AccessDeniedException("/x/ks.jks")));
    }

    @Test
    void addsTheReasonOfOtherFileSystemFailures() {
        assertEquals(
                "/x/ks.jks: Is a directory",
                FileMessages.describe(new FileSystemException("/x/ks.jks", null, "Is a directory")));
    }

    @Test
    void findsTheFileSystemFailureBehindAWrapper() {
        Exception wrapped = new Exception("wrapper", new NoSuchFileException("/x/ks.jks"));
        assertEquals("No such file: /x/ks.jks", FileMessages.describe(wrapped));
        assertEquals("Failed to list: No such file: /x/ks.jks", FileMessages.detail("Failed to list", wrapped));
        assertEquals("Failed to list", FileMessages.detail("Failed to list", new IOException("boom")));
    }

    @Test
    void keepsTheMessageOfOtherFailures() {
        assertEquals("boom", FileMessages.describe(new IOException("boom")));
    }
}
