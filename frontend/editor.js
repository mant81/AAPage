import * as vaultCrypto from "./vault-crypto.mjs";
window.DIMVault = vaultCrypto;
import * as backupCrypto from "./backup-crypto.mjs";
window.DIMBackup = backupCrypto;
import QRCode from "qrcode";
window.DIMAdminQR = (uri) =>
  QRCode.toDataURL(uri, { width: 240, margin: 2, errorCorrectionLevel: "M" });
import { Editor } from "@tiptap/core";
import StarterKit from "@tiptap/starter-kit";
import { TableKit } from "@tiptap/extension-table";
import TaskList from "@tiptap/extension-task-list";
import TaskItem from "@tiptap/extension-task-item";
import { Markdown } from "@tiptap/markdown";
import { Plugin } from "@tiptap/pm/state";
const StableTaskItem = TaskItem.extend({
  addAttributes() {
    return {
      ...this.parent?.(),
      itemId: {
        default: null,
        parseHTML: (e) => e.getAttribute("data-item-id"),
        renderHTML: (attrs) =>
          attrs.itemId ? { "data-item-id": attrs.itemId } : {},
      },
    };
  },
  addProseMirrorPlugins() {
    return [
      ...(this.parent?.() || []),
      new Plugin({
        appendTransaction(transactions, oldState, state) {
          const ids = new Set(),
            tr = state.tr;
          let changed = false;
          state.doc.descendants((node, pos) => {
            if (node.type.name !== "taskItem") return;
            let id = node.attrs.itemId;
            if (
              typeof id !== "string" ||
              !/^[A-Za-z0-9_-]{1,100}$/.test(id) ||
              ids.has(id)
            ) {
              id = crypto.randomUUID();
              tr.setNodeMarkup(pos, undefined, { ...node.attrs, itemId: id });
              changed = true;
            }
            ids.add(id);
          });
          return changed ? tr : null;
        },
      }),
    ];
  },
});

window.createDIMEditor = (element, page, onChange, options = {}) => {
  const instance = new Editor({
    element,
    extensions: [
      StarterKit.configure({
        link: { openOnClick: false, protocols: ["https", "http", "mailto"] },
      }),
      TableKit,
      TaskList,
      StableTaskItem.configure({
        nested: true,
        a11y: {
          checkboxLabel: (node) =>
            (node.textContent || "빈 체크 항목") + " 완료 전환",
        },
      }),
      Markdown,
    ],
    content: page.content || page.body || "",
    contentType: page.content ? "json" : "markdown",
    editorProps: {
      handleKeyDown: (view, event) => {
        if (
          options.slash !== false &&
          event.key === "/" &&
          !event.isComposing &&
          !view.composing &&
          view.state.selection.empty &&
          !view.state.selection.$from.parent.textContent
        ) {
          event.preventDefault();
          window.DIMSlashMenu?.();
          return true;
        }
        return false;
      },
      attributes: {
        role: "textbox",
        "aria-label": "페이지 본문",
        "aria-multiline": "true",
        "data-placeholder": "생각을 자유롭게 기록하세요…",
      },
    },
    onUpdate: ({ editor }) => onChange(editor.getJSON(), editor.getMarkdown()),
  });

  instance.commands.command(() => true);
  return instance;
};

import * as attachmentCrypto from "./attachment-crypto.mjs";
window.DIMAttachment=attachmentCrypto;
