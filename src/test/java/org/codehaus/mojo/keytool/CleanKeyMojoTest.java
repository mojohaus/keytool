package org.codehaus.mojo.keytool;

/*
 * Copyright 2005-2011 The Codehaus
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

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit Test class that test the removal of an existing and non existing
 * keystore file.
 *
 * @author Sharmarke Aden (<a href="mailto:saden1@gmail.com">saden</a>)
 * @author $Author$
 * @version $Revision$
 */
class CleanKeyMojoTest {

    @TempDir
    private Path tempDir;

    private final CleanKeyMojo mojo = new CleanKeyMojo();

    @Test
    void deletesTheKeystore() throws Exception {
        Path keystore = Files.createFile(tempDir.resolve("test.jks"));
        mojo.setKeystore(keystore.toString());

        mojo.execute();

        assertFalse(Files.exists(keystore));
    }

    @Test
    void skipKeepsTheKeystore() throws Exception {
        Path keystore = Files.createFile(tempDir.resolve("test.jks"));
        mojo.setKeystore(keystore.toString());
        mojo.setSkip(true);

        mojo.execute();

        assertTrue(Files.exists(keystore));
    }

    @Test
    void missingKeystoreDoesNotFailTheBuild() {
        mojo.setKeystore(tempDir.resolve("missing.jks").toString());

        assertDoesNotThrow(mojo::execute);
    }
}
