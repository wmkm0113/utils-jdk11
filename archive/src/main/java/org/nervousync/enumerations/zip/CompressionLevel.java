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
 * <h2 class="en-US">Enumeration value of compression level</h2>
 * <h2 class="zh-CN">压缩等级枚举</h2>
 *
 * @author Steven Wee	<a href="mailto:wmkm0113@gmail.com">wmkm0113@gmail.com</a>
 * @version $Revision: 1.0.0 $ $Date: Oct 15, 2026 09:37:28 $
 */
public enum CompressionLevel {
	/**
	 * <span class="en-US">Fastest</span>
	 * <span class="zh-CN">以最快速度压缩</span>
	 */
	FASTEST,
	/**
	 * <span class="en-US">Fast</span>
	 * <span class="zh-CN">快速压缩</span>
	 */
	FAST,
	/**
	 * <span class="en-US">Normal</span>
	 * <span class="zh-CN">常规压缩</span>
	 */
	NORMAL,
	/**
	 * <span class="en-US">Maximum</span>
	 * <span class="zh-CN">高压缩等级</span>
	 */
	MAXIMUM,
	/**
	 * <span class="en-US">Ultra</span>
	 * <span class="zh-CN">最高压缩等级</span>
	 */
	ULTRA
}