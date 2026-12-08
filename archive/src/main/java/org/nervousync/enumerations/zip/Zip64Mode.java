/*
 * Licensed to the Nervousync Studio (NSYC) under one or more
 * contributor license agreements. See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License.  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.nervousync.enumerations.zip;

/**
 * <h2 class="en-US">Enumeration value of the Zip64 mode</h2>
 * <h2 class="zh-CN">Zip64模式枚举</h2>
 *
 * @author Steven Wee	<a href="mailto:wmkm0113@gmail.com">wmkm0113@gmail.com</a>
 * @version $Revision: 1.0.0 $ $Date: Oct 15, 2026 09:37:28 $
 */
public enum Zip64Mode {
	/**
	 * <span class="en-US">Select automatically</span>
	 * <span class="zh-CN">自动选择处理方式</span>
	 */
	AUTO,
	/**
	 * <span class="en-US">Always use ZIP64 encoding</span>
	 * <span class="zh-CN">始终使用 ZIP64 编码</span>
	 */
	ALWAYS,
	/**
	 * <span class="en-US">Disable ZIP64 encoding</span>
	 * <span class="zh-CN">禁用 ZIP64 编码</span>
	 */
	NEVER
}