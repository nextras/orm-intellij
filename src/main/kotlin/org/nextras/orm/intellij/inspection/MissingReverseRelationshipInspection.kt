package org.nextras.orm.intellij.inspection

import com.intellij.codeInsight.intention.preview.IntentionPreviewInfo
import com.intellij.codeInspection.LocalQuickFix
import com.intellij.codeInspection.ProblemDescriptor
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.TextRange
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiElementVisitor
import com.intellij.psi.PsiFile
import com.intellij.psi.SmartPointerManager
import com.intellij.psi.SmartPsiElementPointer
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.documentation.phpdoc.psi.tags.PhpDocPropertyTag
import com.jetbrains.php.lang.documentation.phpdoc.psi.tags.PhpDocTag
import com.jetbrains.php.lang.inspections.PhpInspection
import com.jetbrains.php.lang.psi.elements.PhpClass
import com.jetbrains.php.lang.psi.resolve.types.PhpType
import com.jetbrains.php.lang.psi.visitors.PhpElementVisitor
import org.nextras.orm.intellij.utils.OrmUtils
import org.nextras.orm.intellij.utils.PhpIndexUtils

/**
 * Reports a relationship modifier `{m:1 Author::$books}` whose reverse property does not exist on the target entity
 * and offers to declare it.
 */
class MissingReverseRelationshipInspection : PhpInspection() {
	override fun getShortName(): String {
		return "NextrasOrmMissingReverseRelationship"
	}

	override fun buildVisitor(problemsHolder: ProblemsHolder, isOnTheFly: Boolean): PsiElementVisitor {
		return object : PhpElementVisitor() {
			override fun visitPhpDocTag(tag: PhpDocTag) {
				if (tag !is PhpDocPropertyTag) return
				val match = MODIFIER.find(tag.text) ?: return
				val (left, right, targetName, reverseName, options) = match.destructured
				if (ONE_SIDED.containsMatchIn(options)) return

				val property = tag.property ?: return
				val sourceClass = property.containingClass ?: return
				val phpIndex = PhpIndex.getInstance(tag.project)
				if (!OrmUtils.OrmClass.ENTITY.`is`(sourceClass, phpIndex)) return

				val targetFqn = PhpIndexUtils.getFqnForClassNameByContext(tag, targetName) ?: return
				val targetClass = PhpIndexUtils.getByType(PhpType().add(targetFqn), phpIndex)
					.firstOrNull { OrmUtils.OrmClass.ENTITY.`is`(it, phpIndex) }
					?: return
				if (targetClass.findFieldByName(reverseName, false) != null) return

				val source = relativeClassName(sourceClass, targetClass)
				val isMain = IS_MAIN.containsMatchIn(options)
				val reverseDeclaration = when ("$left:$right") {
					"1:m" -> "$source \$$reverseName {m:1 $source::\$${property.name}}"
					"m:1" -> "\\Nextras\\Orm\\Relationships\\OneHasMany<$source> \$$reverseName {1:m $source::\$${property.name}}"
					"m:m" -> "\\Nextras\\Orm\\Relationships\\ManyHasMany<$source> \$$reverseName {m:m $source::\$${property.name}${if (isMain) "" else ", isMain=true"}}"
					else -> "${if (isMain) "$source|null" else source} \$$reverseName {1:1 $source::\$${property.name}${if (isMain) "" else ", isMain=true"}}"
				}

				val variableRange = match.groups[4]!!.range
				problemsHolder.registerProblem(
					tag,
					TextRange(variableRange.first - 1, variableRange.last + 1),
					"Reverse property ${targetClass.name}::\$$reverseName is not defined",
					AddReversePropertyFix(SmartPointerManager.createPointer(targetClass), reverseDeclaration),
				)
			}
		}
	}

	private fun relativeClassName(cls: PhpClass, context: PhpClass): String {
		return if (cls.namespaceName == context.namespaceName) cls.name else cls.fqn
	}

	private class AddReversePropertyFix(
		private val targetClass: SmartPsiElementPointer<PhpClass>,
		private val declaration: String,
	) : LocalQuickFix {
		override fun getFamilyName(): String {
			return "Add reverse relationship property"
		}

		override fun getName(): String {
			return "Add @property $declaration to ${targetClass.element?.name}"
		}

		override fun getElementToMakeWritable(currentFile: PsiFile): PsiElement? {
			return targetClass.element?.containingFile
		}

		override fun generatePreview(project: Project, previewDescriptor: ProblemDescriptor): IntentionPreviewInfo {
			// the fix edits another file, the default preview copies only the current one
			return IntentionPreviewInfo.EMPTY
		}

		override fun applyFix(project: Project, descriptor: ProblemDescriptor) {
			val cls = targetClass.element ?: return
			val documentManager = PsiDocumentManager.getInstance(project)
			val document = documentManager.getDocument(cls.containingFile) ?: return
			val docComment = cls.docComment
			if (docComment != null) {
				val closingOffset = docComment.textRange.endOffset - 2
				val lineStart = document.getLineStartOffset(document.getLineNumber(closingOffset))
				val beforeClosing = document.charsSequence.subSequence(lineStart, closingOffset)
				if (beforeClosing.isBlank()) {
					document.insertString(lineStart, "$beforeClosing* @property $declaration\n")
				} else {
					val indent = indentOf(document.charsSequence, docComment.textRange.startOffset)
					document.insertString(closingOffset, "\n$indent * @property $declaration\n$indent ")
				}
			} else {
				val offset = cls.textRange.startOffset
				val indent = indentOf(document.charsSequence, offset)
				document.insertString(offset, "/**\n$indent * @property $declaration\n$indent */\n$indent")
			}
			documentManager.commitDocument(document)
		}

		private fun indentOf(text: CharSequence, offset: Int): String {
			var start = offset
			while (start > 0 && (text[start - 1] == ' ' || text[start - 1] == '\t')) start--
			return text.subSequence(start, offset).toString()
		}
	}

	companion object {
		private val MODIFIER = Regex("""\{\s*([1m]):([1m])\s+([\w\\]+)::\$(\w+)([^}]*)}""")
		private val ONE_SIDED = Regex("""\boneSided\s*=\s*true\b""")
		private val IS_MAIN = Regex("""\bisMain\s*=\s*true\b""")
	}
}
