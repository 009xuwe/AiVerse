# Role System

A role is a reusable "AI persona": each role contains a name, an avatar, and settings (prompt fragments) that influence the AI's behavior and tone. When a conversation starts, the system injects the selected role's settings into the system prompt so the AI answers according to that persona.

The app ships with a number of preset roles that work out of the box; you can also create custom roles and switch them for a conversation at any time.

Role Settings Influence the AI

The selected role's settings are injected into the system prompt at the start of a conversation, directly affecting the AI's tone and behavior.

## Switching the Conversation Role

At the bottom of the sidebar there is a role entry (**moved from the chat top bar to the sidebar in 1.0.5**) showing the avatar, name, and bound workspace of the role used by the current conversation. Tap it to open the role selection drawer, which lists all available roles (with avatars and names); selecting one binds that role to the **current conversation**.

-   **Default Role**: Choosing "Default Role" means no specific role is bound and the AI answers in its default manner.
-   **Bound to the Current Conversation**: Switching roles only affects the current conversation and does not change other conversations.
-   Role avatars appear in the sidebar role entry, the role selection drawer, and other places.

## New Conversations Carry Over the Last Role

After you have switched roles, newly created conversations carry over the role you chose last, so you do not have to switch every time (**from 1.0.3**).

Existing older conversations each keep their original role and are unaffected.

## Role and Workspace Binding

In the role edit page you can assign a "bound workspace" to a role. When bound, new conversations created with that role selected are automatically placed in the corresponding workspace, achieving a "switch role = switch environment" isolation experience (similar to qwenpaw's workspace mechanism).

-   **Not Bound**: Default behavior; new conversations follow the currently selected workspace.
-   **Bound Workspace**: A recommendation only; new conversations still start in the current workspace and are no longer pulled into the bound one. The dropdown in the role editor selects the binding, and the session management page's bucketing and filtering work automatically.
-   **Compatibility**: Old data (workspaceId = null) is fully compatible with unchanged behavior; backup export and import both preserve this field.

In the role edit page, the "Bound Workspace" dropdown is only for choosing which workspace to bind (or "None"); it does not contain a create entry. Creating and managing workspaces is done uniformly through the "Manage workspaces" panel below (create, rename, delete, and add external directories). In the role editing context, tapping a workspace in that panel only binds it to the current role and does not switch the global current workspace; tapping from other entries (such as the chat top bar) still switches the global workspace as before.

Once a workspace is bound, conversations are bucketed by workspace. For how to view and filter conversations by workspace, see [Session Management](/en/guide/sessions). The role detail page and the role entry in the sidebar also show the current binding; when unbound, they show "Follow current workspace". When a bound workspace is deleted, all roles automatically drop that binding and fall back to following the current workspace; the role editor no longer shows the deleted workspace.

## Managing Roles

Under "Settings → Roles" you can manage all roles. Built-in preset roles and custom roles are managed together.

When creating or editing a role, the following fields are available:

-   **Name**: the role's display name, with a length limit (about 8 Chinese characters / 24 Latin characters); you get a prompt if it is too long.
-   **Description**: a one-line summary of what the role is for, to help tell roles apart in the list.
-   **Identity prompt text**: the core setting actually injected into the system prompt that shapes the AI's tone and behavior.
-   **Tags**: for categorization; separate multiple tags with commas.
-   **Avatar**: an Emoji, an image (a hand-entered URL/path or picked from your album), or none.
-   **Bound workspace**: optional; when a new conversation is created with this role selected, it is placed in the bound workspace automatically.

-   **Create**: Tap the "＋" in the top-right corner, fill in the name, pick an avatar from your album, and set the prompt content.
-   **Edit**: Tap a role to enter its detail page, then tap edit to change the name, avatar, and settings content.
-   **Name Length**: The name has a length limit; you get a prompt if it is too long.
-   **Enable / Disable**: You can disable custom roles you do not need; once disabled they no longer appear in the switchable list. Built-in preset roles cannot be disabled, and their persona text is always injected. If you do not want a built-in role's default persona, you can clear its persona text on the edit page.
-   **Delete**: You can delete custom roles.

## Importing a Role from a Markdown File

In the "Identity" group of the role edit page, tap "Import" to fill in a role quickly from a Markdown or plain-text file (`.md` / `.txt`):

-   **Body**: the file's body is written into the "identity prompt" box.
-   **Description**: if the body starts with a leading comment of the form `<!-- description -->`, it is extracted as the "description" (only filled in when the description is empty).
-   **Name**: if the name is still empty, it defaults to the file name (without the extension); it is truncated automatically if it exceeds the length limit.

A name or description you have already filled in is not overwritten by the imported content, so you can build the skeleton first and import the body afterwards.

## SillyTavern Character Cards (V1 / V2 / V3)

The import button in the top bar of the role list reads SillyTavern character cards directly; the list and the editor share the same parser:

-   **Formats**: V1 (flat fields), V2 (`spec: chara_card_v2`) and V3 (`spec: chara_card_v3`) all work, as plain JSON or as a PNG with an embedded card.
-   **Field mapping**: name, description and tags map straight across; the card's description, personality, scenario, first message (plus alternates), example dialogue, system prompt and post-history instructions are folded into the identity prompt under short headings, so nothing is lost.
-   **Avatar**: a PNG card's image becomes the role avatar; JSON cards have none, pick one in the editor afterwards.
-   **Export**: the download button on the role detail page writes a V3 card JSON (it also carries the V2 fields, so older readers still load it), with the identity prompt in `system_prompt` and the description in `creator_notes`.

## Roles and Backup

Roles are exported and imported together with "Backup & Restore". After restoring a backup, the roles and their bindings to conversations are restored as well.
