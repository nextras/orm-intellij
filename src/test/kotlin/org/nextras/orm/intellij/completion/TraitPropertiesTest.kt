package org.nextras.orm.intellij.completion

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.jetbrains.php.lang.documentation.phpdoc.psi.PhpDocProperty

class TraitPropertiesTest : BasePlatformTestCase() {
	override fun setUp() {
		super.setUp()
		myFixture.addFileToProject(
			"orm.php",
			"""
			<?php
			namespace Nextras\Orm\Entity {
				interface IEntity {}
				abstract class Entity implements IEntity {
					public function setValue(string ${'$'}name, ${'$'}value) {}
					protected function setReadOnlyValue(string ${'$'}name, ${'$'}value) {}
				}
			}
			namespace Nextras\Orm\Collection { interface ICollection {} }
			namespace App {
				use Nextras\Orm\Collection\ICollection;
				/**
				 * @property \DateTimeImmutable ${'$'}createdAt
				 * @property-read int ${'$'}version
				 */
				trait Timestamps {}
				/**
				 * @property Book ${'$'}lastBook {1:1 Book, oneSided=true}
				 */
				trait HasLastBook { use Timestamps; }
				/**
				 * @property int ${'$'}id
				 * @property string ${'$'}name
				 */
				class Author extends \Nextras\Orm\Entity\Entity { use HasLastBook; }
				/**
				 * @property int ${'$'}id
				 * @property string ${'$'}title
				 */
				class Book extends \Nextras\Orm\Entity\Entity { use Timestamps; }
				class AuthorsRepository {
					/** @return ICollection<Author> */
					public function findBy(array ${'$'}conds) {}
				}
			}
			""".trimIndent()
		)
	}

	private fun configure(code: String) {
		myFixture.configureByText(
			"test.php",
			"""
			<?php
			/** @var \App\AuthorsRepository ${'$'}repo */
			/** @var \App\Author ${'$'}author */
			$code
			""".trimIndent()
		)
	}

	private fun completeAll(code: String): List<String> {
		configure(code)
		myFixture.completeBasic()
		return myFixture.lookupElementStrings.orEmpty()
	}

	fun testFindByCompletesTraitProperties() {
		assertContainsElements(completeAll("\$repo->findBy(['<caret>']);"), "name", "createdAt", "lastBook->")
	}

	fun testFindByCompletesTraitPropertiesOnRelationship() {
		assertContainsElements(completeAll("\$repo->findBy(['lastBook-><caret>']);"), "lastBook->title", "lastBook->createdAt")
	}

	fun testSetValueCompletesTraitProperties() {
		assertContainsElements(completeAll("\$author->setValue('<caret>', 1);"), "name", "createdAt")
	}

	fun testSetReadOnlyValueCompletesTraitProperties() {
		myFixture.configureByText(
			"entity.php",
			"""
			<?php
			namespace App;
			class Writer extends \Nextras\Orm\Entity\Entity {
				use Timestamps;
				public function onCreate() {
					vers<caret>
				}
			}
			""".trimIndent()
		)
		if (myFixture.completeBasic() == null) {
			// the only variant got inserted directly
			assertTrue(myFixture.editor.document.text, myFixture.editor.document.text.contains("setReadOnlyValue('version'"))
		} else {
			assertContainsElements(myFixture.lookupElementStrings.orEmpty(), "version")
		}
	}

	private fun resolve(code: String): String? {
		configure(code)
		val ref = myFixture.file.findReferenceAt(myFixture.caretOffset) ?: return null
		return (ref.resolve() as? PhpDocProperty)?.let { "${it.containingClass?.name}::${it.name}" }
	}

	fun testFindByResolvesTraitProperty() {
		assertEquals("Timestamps::createdAt", resolve("\$repo->findBy(['created<caret>At' => 1]);"))
	}

	fun testFindByResolvesPathThroughTraitRelationship() {
		assertEquals("Book::title", resolve("\$repo->findBy(['lastBook->ti<caret>tle' => 1]);"))
	}

	fun testSetValueResolvesTraitProperty() {
		assertEquals("Timestamps::createdAt", resolve("\$author->setValue('created<caret>At', 1);"))
	}
}
