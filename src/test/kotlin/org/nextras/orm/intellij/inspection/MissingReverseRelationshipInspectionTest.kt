package org.nextras.orm.intellij.inspection

import com.intellij.testFramework.fixtures.BasePlatformTestCase

class MissingReverseRelationshipInspectionTest : BasePlatformTestCase() {
	override fun setUp() {
		super.setUp()
		myFixture.enableInspections(MissingReverseRelationshipInspection())
		myFixture.addFileToProject(
			"orm.php",
			"""
			<?php
			namespace Nextras\Orm\Entity {
				interface IEntity {}
				abstract class Entity implements IEntity {}
			}
			""".trimIndent()
		)
	}

	private fun configure(bookDoc: String, authorDoc: String) {
		myFixture.addFileToProject(
			"Author.php",
			"<?php\nnamespace App;\n$authorDoc" + "final class Author extends \\Nextras\\Orm\\Entity\\Entity {}",
		)
		myFixture.configureByText(
			"Book.php",
			"""
			<?php
			namespace App;
			/**
			 * $bookDoc
			 */
			class Book extends \Nextras\Orm\Entity\Entity {}
			""".trimIndent()
		)
	}

	private fun problems() = myFixture.doHighlighting().filter { it.description?.startsWith("Reverse property") == true }

	private fun authorText() = myFixture.psiManager.findFile(myFixture.findFileInTempDir("Author.php"))!!.text

	fun testReportsMissingReverseProperty() {
		configure("@property Author \$author {m:1 Author::\$books}", "/**\n * @property int \$id\n */\n")
		val problems = problems()
		assertEquals(1, problems.size)
		assertEquals("\$books", problems[0].text)
	}

	fun testNoProblemWhenReversePropertyExists() {
		configure(
			"@property Author \$author {m:1 Author::\$books}",
			"/**\n * @property OneHasMany<Book> \$books {1:m Book::\$author}\n */\n",
		)
		assertEmpty(problems())
	}

	fun testNoProblemForOneSidedRelationship() {
		configure("@property Author \$author {m:1 Author::\$books, oneSided=true}", "")
		assertEmpty(problems())
	}

	fun testFixAddsPropertyToDocComment() {
		configure("@property Author \$author {m:1 Author::\$bo<caret>oks}", "/**\n * @property int \$id\n */\n")
		myFixture.launchAction(myFixture.findSingleIntention("Add @property"))
		assertEquals(
			"""
			<?php
			namespace App;
			/**
			 * @property int ${'$'}id
			 * @property \Nextras\Orm\Relationships\OneHasMany<Book> ${'$'}books {1:m Book::${'$'}author}
			 */
			final class Author extends \Nextras\Orm\Entity\Entity {}
			""".trimIndent(),
			authorText(),
		)
	}

	fun testFixCreatesDocComment() {
		configure("@property ManyHasMany<Author> \$authors {m:m Author::\$bo<caret>oks, isMain=true}", "")
		myFixture.launchAction(myFixture.findSingleIntention("Add @property"))
		assertEquals(
			"""
			<?php
			namespace App;
			/**
			 * @property \Nextras\Orm\Relationships\ManyHasMany<Book> ${'$'}books {m:m Book::${'$'}authors}
			 */
			final class Author extends \Nextras\Orm\Entity\Entity {}
			""".trimIndent(),
			authorText(),
		)
	}
}
