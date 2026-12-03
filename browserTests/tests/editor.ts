import { expect, type Locator, type Page } from '@playwright/test';

/*
 * The demo draws everything on one canvas. Compose also mirrors the semantics tree into
 * the DOM for accessibility (under the viewport's shadow root), which gives each control
 * its bounds, and gives the editor a contenteditable textbox holding its text. The canvas
 * sits above that tree and takes the pointer, so clicks go to the canvas at a control's
 * bounds. While the editor has focus, Compose's web input session keeps a contenteditable
 * field focused; keys and input method events land there. The browser edits that field
 * itself as well, so its value is not proof the editor took an edit: the tests read the
 * editor's text from its semantics node instead.
 */

/** Clicks the canvas at [offset] inside [target]'s bounds, or at its centre. */
export async function clickThroughCanvas(page: Page, target: Locator, offset?: { x: number; y: number }) {
	await target.waitFor();
	const box = await target.boundingBox();
	if (!box) throw new Error(`${target} has no bounds`);
	await page.mouse.click(box.x + (offset?.x ?? box.width / 2), box.y + (offset?.y ?? box.height / 2));
}

/** The field Compose's input session focuses while the editor has focus. */
export const inputField = (page: Page) => page.locator('.compose-backing-field');

/** The editor's node in the accessibility tree. */
export const editorNode = (page: Page) => page.getByRole('textbox', { name: 'Document' });

/**
 * The demo list's entry for [title], a radio button named by its title and then its description.
 */
export const demoEntry = (page: Page, title: string) =>
	page.getByRole('radio', { name: new RegExp(`^${title}\\b`) });

/**
 * Opens the demo [title] from the list, and waits for its editor to be the only one, holding
 * text that [isItsText] accepts. The list opens beside a demo that has an editor of its own,
 * which stays on screen until the click lands.
 */
export async function openDemo(page: Page, title: string, isItsText: (text: string) => boolean) {
	await page.goto('/');
	await clickThroughCanvas(page, demoEntry(page, title));
	await expect
		.poll(async () => {
			try {
				return (await editorNode(page).count()) === 1 && isItsText(await documentText(page));
			} catch {
				// The editor left the page between the two reads.
				return false;
			}
		})
		.toBe(true);
}

/** Opens the demo's blank editor and focuses it with a click near its top left. */
export async function openBlankEditor(page: Page) {
	await openDemo(page, 'Blank document', text => text === '');
	await clickThroughCanvas(page, editorNode(page), { x: 20, y: 20 });
	await expect(inputField(page)).toBeFocused();
}

/** The editor's text as its semantics report it: text nodes, with a line break for each `<br>`. */
export function documentText(page: Page): Promise<string> {
	return editorNode(page).evaluate(node =>
		[...node.childNodes]
			.map(child => (child.nodeName === 'BR' ? '\n' : child.nodeType === Node.TEXT_NODE ? child.textContent : ''))
			.join(''),
	);
}

/** Waits for the editor's text to be [text]. */
export async function expectText(page: Page, text: string) {
	await expect.poll(() => documentText(page)).toBe(text);
}

/**
 * Waits for the input field's caret to reach [offset], with nothing selected. The
 * session copies the editor's caret into the field a frame after a key moves it, and a
 * browser input method composes at the field's caret, so a composition started sooner
 * lands where the caret was. A person cannot start one that fast.
 */
export async function awaitFieldCaret(page: Page, offset: number) {
	await awaitFieldSelection(page, offset, offset);
}

/**
 * Waits for the input field to select [start] to [end]. The field takes the editor's
 * selection a frame after a key, without its direction, and the browser places the next
 * edit, or extends the next Shift+Arrow, from the field's own.
 */
export async function awaitFieldSelection(page: Page, start: number, end: number) {
	await expect
		.poll(() => inputField(page).evaluate(field => {
			// The field is one text node; its selection is read through the shadow root.
			const root = field.getRootNode() as ShadowRoot & { getSelection?: () => Selection | null };
			const selection = root.getSelection?.() ?? window.getSelection();
			if (!selection || selection.rangeCount === 0) return null;
			const range = selection.getRangeAt(0);
			return [range.startOffset, range.endOffset];
		}))
		.toEqual([start, end]);
}
