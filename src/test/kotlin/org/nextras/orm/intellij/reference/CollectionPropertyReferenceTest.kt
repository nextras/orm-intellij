package org.nextras.orm.intellij.reference

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.jetbrains.php.lang.documentation.phpdoc.psi.PhpDocProperty

class CollectionPropertyReferenceTest : BasePlatformTestCase() {
	override fun setUp() {
		super.setUp()
		myFixture.addFileToProject(
			"orm.php",
			"""
			<?php
			namespace Nextras\Orm\Entity { interface IEntity {} abstract class Entity implements IEntity {} }
			namespace Nextras\Orm\Relationships { class HasMany {} class OneHasMany extends HasMany {} }
			namespace Nextras\Orm\Collection { interface ICollection { const AND = 'AND'; const OR = 'OR'; } }
			namespace App {
				use Nextras\Orm\Collection\ICollection;
				/**
				 * @property int ${'$'}id
				 * @property string ${'$'}name
				 * @property \Nextras\Orm\Relationships\OneHasMany<Book> ${'$'}books {1:m Book::${'$'}author}
				 */
				class Author extends \Nextras\Orm\Entity\Entity {}
				/**
				 * @property int ${'$'}id
				 * @property string ${'$'}title
				 * @property Author ${'$'}author {m:1 Author::${'$'}books}
				 */
				class Book extends \Nextras\Orm\Entity\Entity {}
				class AuthorsRepository {
					/** @return ICollection<Author> */
					public function findBy(array ${'$'}conds) {}
					/** @return ICollection<Author> */
					public function orderBy(${'$'}expr) {}
					/** @return ICollection<Author> */
					public function other(array ${'$'}conds) {}
				}
			}
			""".trimIndent()
		)
	}

	private fun resolveAtCaret(call: String): String? {
		myFixture.configureByText(
			"test.php",
			"""
			<?php
			use Nextras\Orm\Collection\ICollection;
			/** @var \App\AuthorsRepository ${'$'}repo */
			$call;
			""".trimIndent()
		)
		val ref = myFixture.file.findReferenceAt(myFixture.caretOffset) ?: return null
		return (ref.resolve() as? PhpDocProperty)?.let { "${it.containingClass?.name}::${it.name}" }
	}

	fun testKey() {
		assertEquals("Author::name", resolveAtCaret("\$repo->findBy(['na<caret>me' => 'x'])"))
	}

	fun testKeyPath() {
		assertEquals("Book::title", resolveAtCaret("\$repo->findBy(['books->ti<caret>tle' => 'x'])"))
	}

	fun testIncompleteArray() {
		assertEquals("Book::title", resolveAtCaret("\$repo->findBy(['books->ti<caret>tle'])"))
	}

	fun testOrderByString() {
		assertEquals("Author::name", resolveAtCaret("\$repo->orderBy('na<caret>me')"))
	}

	fun testNestedKey() {
		assertEquals(
			"Book::title",
			resolveAtCaret("\$repo->findBy([ICollection::AND, ['books->ti<caret>tle' => 'Book 1']])")
		)
	}

	fun testDeeplyNestedKey() {
		assertEquals(
			"Author::name",
			resolveAtCaret("\$repo->findBy([ICollection::OR, [ICollection::AND, ['na<caret>me' => 'x']], ['id' => 1]])")
		)
	}

	fun testNestedIncompleteArray() {
		assertEquals("Author::name", resolveAtCaret("\$repo->findBy([ICollection::AND, ['na<caret>me']])"))
	}

	fun testValueIsNotReference() {
		assertNull(resolveAtCaret("\$repo->findBy(['name' => 'na<caret>me'])"))
	}

	fun testNestedValueIsNotReference() {
		assertNull(resolveAtCaret("\$repo->findBy(['id' => ['na<caret>me']])"))
	}

	fun testNestedInOtherCallIsNotReference() {
		assertNull(resolveAtCaret("\$repo->findBy(['id' => \$repo->other(['na<caret>me' => 1])])"))
	}

	fun testOtherMethodIsNotReference() {
		assertNull(resolveAtCaret("\$repo->other(['na<caret>me' => 'x'])"))
	}

	fun testUnterminatedArray() {
		assertEquals("Book::title", resolveAtCaret("\$repo->findBy(['books->ti<caret>tle'"))
	}

	fun testUnterminatedNestedArray() {
		assertEquals("Book::title", resolveAtCaret("\$repo->findBy([ICollection::AND, ['books->ti<caret>tle' =>"))
	}

	private fun assertCompletes(call: String, expected: String) {
		myFixture.configureByText(
			"test.php",
			"""
			<?php
			use Nextras\Orm\Collection\ICollection;
			/** @var \App\AuthorsRepository ${'$'}repo */
			$call;
			""".trimIndent()
		)
		val items = myFixture.completeBasic()
		if (items == null) {
			// the only variant got inserted directly
			assertTrue(myFixture.editor.document.text, myFixture.editor.document.text.contains("'$expected'"))
		} else {
			assertContainsElements(myFixture.lookupElementStrings.orEmpty(), expected)
		}
	}

	fun testCompletion() {
		assertCompletes("\$repo->findBy(['books->ti<caret>'])", "books->title")
	}

	fun testNestedCompletion() {
		assertCompletes("\$repo->findBy([ICollection::AND, ['books->ti<caret>']])", "books->title")
	}

	fun testNestedCompletionOfSecondKey() {
		assertCompletes("\$repo->findBy([ICollection::AND, ['id' => 1, 'na<caret>']])", "name")
	}
}
