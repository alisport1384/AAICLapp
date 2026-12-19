"""Patch an existing bundled Worker without storing its source or secrets in this repository."""
import pathlib
import sys

TOOLS = r'''
const AAICL_LOCAL_TOOLS = [
  {type:"function", function:{name:"workspace_create_clone", description:"Create a separate child clone workspace. Returns its id for subsequent file operations.", parameters:{type:"object", properties:{name:{type:"string"}}, required:["name"]}}},
  {type:"function", function:{name:"workspace_list", description:"List files within the current workspace or a child clone created by it. Use empty path for root.", parameters:{type:"object", properties:{path:{type:"string"}, clone_id:{type:"string"}}, required:["path"]}}},
  {type:"function", function:{name:"workspace_read", description:"Read a file in current workspace or its child clone; encoding may be utf8 or base64.", parameters:{type:"object", properties:{path:{type:"string"}, clone_id:{type:"string"}, encoding:{type:"string", enum:["utf8","base64"]}}, required:["path"]}}},
  {type:"function", function:{name:"workspace_write", description:"Write or replace a file in current workspace or its child clone; encoding may be utf8 or base64.", parameters:{type:"object", properties:{path:{type:"string"}, content:{type:"string"}, clone_id:{type:"string"}, encoding:{type:"string", enum:["utf8","base64"]}}, required:["path","content"]}}}
];
const AAICL_LOCAL_NAMES = new Set(AAICL_LOCAL_TOOLS.map(t => t.function.name));
function aaiclTrace(value) {
  if (!Array.isArray(value) || value.length > 80 || JSON.stringify(value).length > 8000000) throw new Error("Invalid workspace trace");
  return value.map(item => {
    if (!item || typeof item !== "object") throw new Error("Invalid workspace trace item");
    if (item.role === "assistant" && Array.isArray(item.tool_calls) && item.tool_calls.length <= 16) {
      return {role:"assistant", content:typeof item.content === "string" ? item.content.slice(0,16000) : null, tool_calls:item.tool_calls};
    }
    if (item.role === "tool" && typeof item.tool_call_id === "string" && typeof item.content === "string" && item.content.length <= 3000000) {
      return {role:"tool", tool_call_id:item.tool_call_id, content:item.content};
    }
    throw new Error("Invalid workspace trace role");
  });
}
'''

def replace_once(src, old, new):
    count = src.count(old)
    if count != 1:
        raise ValueError(f'Expected exactly one patch point, found {count}')
    return src.replace(old, new, 1)

def patch(src):
    src = replace_once(src, 'async function runAgent(env, userMessage, history = [], mode = "normal", publicOrigin) {', TOOLS + '\nasync function runAgent(env, userMessage, history = [], mode = "normal", publicOrigin, workspace = null) {')
    src = replace_once(src, '  const activeTools = colabFeatureEnabled ? TOOLS : TOOLS.filter((tool) => tool?.function?.name !== "create_colab_notebook");', '  const baseTools = colabFeatureEnabled ? TOOLS : TOOLS.filter((tool) => tool?.function?.name !== "create_colab_notebook");\n  const activeTools = workspace ? [...baseTools, ...AAICL_LOCAL_TOOLS] : baseTools;')
    needle = '  const callLLM = /* @__PURE__ */ __name(async (maxTokens) => await env.AI.run(LLM_MODEL, {'
    prefix = '''  const traceStart = messages.length;
  if (workspace) {
    messages[0].content += "\\nLocal workspace tools are available. Use workspace_create_clone to create a clone; use workspace_list, workspace_read and workspace_write to manage files in the current clone or the child clone returned by workspace_create_clone. Never claim a file operation succeeded without a tool result.";
    messages.push(...aaiclTrace(workspace.trace || []));
  }
'''
    src = replace_once(src, needle, prefix + needle)
    src = replace_once(src, '    messages.push({\n      role: "assistant",\n      content: message?.content ?? null,\n      tool_calls: toolCalls\n    });', '''    if (workspace) toolCalls = toolCalls.map(call => call.id ? call : {...call, id: crypto.randomUUID()});
    messages.push({
      role: "assistant",
      content: message?.content ?? null,
      tool_calls: toolCalls
    });
    const aaiclPending = [];''')
    src = replace_once(src, '      if (name) toolsUsed.push(name);\n      const rawArgs = call.arguments ?? call.function?.arguments ?? {};', '''      if (name) toolsUsed.push(name);
      if (workspace && AAICL_LOCAL_NAMES.has(name)) {
        const raw = call.arguments ?? call.function?.arguments ?? {};
        const args = typeof raw === "string" ? JSON.parse(raw) : raw;
        aaiclPending.push({id:call.id, name, arguments:args});
        continue;
      }
      const rawArgs = call.arguments ?? call.function?.arguments ?? {};''')
    src = replace_once(src, '    }\n  }\n  return {\n    answer: mode === "obedient" ?', '''    }
    if (workspace && aaiclPending.length) return {answer:"", tools:toolsUsed, thinking:"", codes:codesRun, notebooks, workspace_pending:aaiclPending, workspace_trace:messages.slice(traceStart)};
  }
  return {
    answer: mode === "obedient" ?''')
    old='''      const { answer, tools, thinking, codes, notebooks } = await runAgent(
        env,
        message,
        history,
        mode,
        url.origin
      );
      return Response.json(
        { answer, tools, mode, thinking, codes, notebooks },
        { headers: cors }
      );'''
    new='''      const workspace = body.workspace_protocol === 1 ? {trace: aaiclTrace(body.workspace_trace || [])} : null;
      const result = await runAgent(env, message, history, mode, url.origin, workspace);
      return Response.json({ ...result, mode }, { headers: cors });'''
    return replace_once(src, old, new)

if __name__ == '__main__':
    if len(sys.argv) != 3: raise SystemExit('usage: patch_worker.py SOURCE DESTINATION')
    original = pathlib.Path(sys.argv[1]).read_text(encoding='utf-8')
    pathlib.Path(sys.argv[2]).write_text(patch(original), encoding='utf-8')
