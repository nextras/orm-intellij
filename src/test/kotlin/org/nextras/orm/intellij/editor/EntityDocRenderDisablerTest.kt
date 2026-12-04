package org.nextras.orm.intellij.editor

import com.intellij.codeInsight.documentation.render.DocRenderManager
import com.intellij.openapi.editor.ex.EditorSettingsExternalizable
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class EntityDocRenderDisablerTest : BasePlatformTestCase() {
	override fun setUp() {
		super.setUp()
		EditorSettingsExternalizable.getInstance().isDocCommentRenderingEnabled = true
		myFixture.addFileToProject(
			"orm.php",
			"<?php\nnamespace Nextras\\Orm\\Entity;\ninterface IEntity {}\nabstract class Entity implements IEntity {}\n"
		)
	}

	override fun tearDown() {
		try {
			EditorSettingsExternalizable.getInstance().isDocCommentRenderingEnabled = false
		} finally {
			super.tearDown()
		}
	}

	fun testDisabledInEntity() {
		myFixture.configureByText("Book.php", "<?php\n/** @property int \$id */\nclass Book extends \\Nextras\\Orm\\Entity\\Entity {}\n")
		assertFalse(DocRenderManager.isDocRenderingEnabled(myFixture.editor))
	}

	fun testUntouchedInOtherClass() {
		myFixture.configureByText("Foo.php", "<?php\n/** @property int \$id */\nclass Foo {}\n")
		assertTrue(DocRenderManager.isDocRenderingEnabled(myFixture.editor))
	}
}
