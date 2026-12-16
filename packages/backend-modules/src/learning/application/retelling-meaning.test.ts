import { describe, expect, it } from "vitest";
import { consistentRetellingMeaning } from "./retelling-meaning.js";

describe("learner translation cross-check", () => {
  it.each([
    ["Call me at seven.", "七点给我打电话。"],
    ["Call me at 7:00.", "七点给我打电话。"],
    ["Please come at 7:30.", "请七点半来。"],
    ["Come at 9 a.m.", "请上午九点来。"],
    ["Come at five pm.", "请下午五点来。"],
    ["Please come at eight thirty.", "请８：３０来。"],
    ["I need twenty-three tickets.", "我要二十三张票。"],
    ["There were sixty two people.", "有62人。"],
    ["We have 208 books.", "我们有两百零八本书。"],
    ["Move it from 3:15 to 4:30.", "从三点十五改到四点半。"],
    ["I paid 2,500 dollars.", "我付了2500美元。"],
    ["You can't leave on Monday.", "你星期一不能走。"],
    ["Let's go on Sunday.", "我们周天一起去吧。"],
    ["She is coming.", "她要来。"],
  ])("keeps compatible facts from %s", (source, meaning) => {
    expect(consistentRetellingMeaning(source, meaning)).toBe(true);
  });

  it.each([
    ["Call me at seven.", "六点给我打电话。"],
    ["Call me at seven.", "十七点给我打电话。"],
    ["Call me at seven.", "给我打电话。"],
    ["Call me.", "一点给我打电话。"],
    ["Call me at 7:30.", "七点给我打电话。"],
    ["Come at 9 a.m.", "请晚上九点来。"],
    ["Come at five pm.", "请清晨五点来。"],
    ["Call me at seven.", "你说的，七点给我打电话。"],
    ["I need twenty-three tickets.", "我要二十四张票。"],
    ["I need two tickets.", "我要三张票。"],
    ["Move it from 3 to 4.", "从四点改成三点。"],
    ["On Friday at five.", "周五六点。"],
    ["You can't leave.", "你可以走。"],
    ["Can we meet on Tuesday?", "我们星期一见吗？"],
    ["Call me tomorrow.", "Call me tomorrow."],
  ])("drops inconsistent facts from %s", (source, meaning) => {
    expect(consistentRetellingMeaning(source, meaning)).toBe(false);
  });
});
