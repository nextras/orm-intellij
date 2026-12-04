package org.nextras.orm.intellij.editor

import com.intellij.codeInsight.documentation.render.DocRenderManager
import com.intellij.openapi.editor.event.EditorFactoryEvent
import com.intellij.openapi.editor.event.EditorFactoryListener
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.project.DumbService
import com.intellij.psi.PsiManager
import com.intellij.psi.util.PsiTreeUtil
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.psi.PhpFile
import com.jetbrains.php.lang.psi.elements.PhpClass
import org.nextras.orm.intellij.utils.OrmUtils

/**
 * Keeps entity docblocks raw: their @property tags are the entity definition, which the rendered view hides.
 */
class EntityDocRenderDisabler : EditorFactoryListener {
	override fun editorCreated(event: EditorFactoryEvent) {
		val editor = event.editor
		val project = editor.project ?: return
		// shortcut: the class hierarchy needs indexes, so files opened during indexing keep rendering
		if (DumbService.isDumb(project)) return
		val file = FileDocumentManager.getInstance().getFile(editor.document) ?: return
		val psiFile = PsiManager.getInstance(project).findFile(file) as? PhpFile ?: return
		val index = PhpIndex.getInstance(project)
		val isEntityFile = PsiTreeUtil.findChildrenOfType(psiFile, PhpClass::class.java).any {
			OrmUtils.OrmClass.ENTITY.`is`(it, index) || OrmUtils.OrmClass.EMBEDDABLE.`is`(it, index)
		}
		if (isEntityFile) {
			DocRenderManager.setDocRenderingEnabled(editor, false)
		}
	}
}
